package com.example.infra.notification;

import com.example.infra.config.NotificationProviderLimitProperties;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.LockSupport;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

@Component
public class ProviderCallGate {

    private final Semaphore concurrentCalls;
    private final Semaphore rateTurn = new Semaphore(1, true);
    private final long intervalNanos;
    private final double burstCapacity;
    private final NanoClock nanoClock;
    private final NanoSleeper nanoSleeper;
    private final AtomicInteger activeCalls = new AtomicInteger();
    private final AtomicInteger waitingCalls = new AtomicInteger();
    private long lastRefillAtNanos;
    private double storedPermits = 1.0;

    @Autowired
    public ProviderCallGate(NotificationProviderLimitProperties properties, MeterRegistry meterRegistry) {
        this(properties, meterRegistry, System::nanoTime, LockSupport::parkNanos);
    }

    ProviderCallGate(
            NotificationProviderLimitProperties properties,
            MeterRegistry meterRegistry,
            NanoClock nanoClock,
            NanoSleeper nanoSleeper
    ) {
        this.concurrentCalls = new Semaphore(properties.maxConcurrentCalls(), true);
        this.intervalNanos = TimeUnit.SECONDS.toNanos(1) / properties.requestsPerSecond();
        this.burstCapacity = properties.maxConcurrentCalls();
        this.nanoClock = nanoClock;
        this.nanoSleeper = nanoSleeper;
        this.lastRefillAtNanos = nanoClock.nanoTime();
        Gauge.builder("notification.provider.calls.active", activeCalls, AtomicInteger::get)
                .description("현재 실행 중인 외부 알림 제공자 호출 수")
                .register(meterRegistry);
        Gauge.builder("notification.provider.calls.waiting", waitingCalls, AtomicInteger::get)
                .description("호출량 또는 동시성 제한으로 대기 중인 외부 알림 제공자 호출 수")
                .register(meterRegistry);
    }

    public Permit acquire() throws InterruptedException {
        waitingCalls.incrementAndGet();
        boolean rateTurnAcquired = false;
        boolean concurrentCallAcquired = false;
        try {
            rateTurn.acquire();
            rateTurnAcquired = true;
            waitForRatePermit();
            concurrentCalls.acquire();
            concurrentCallAcquired = true;
            activeCalls.incrementAndGet();
            return new Permit(this);
        } catch (InterruptedException exception) {
            if (concurrentCallAcquired) {
                concurrentCalls.release();
            }
            throw exception;
        } finally {
            if (rateTurnAcquired) {
                rateTurn.release();
            }
            waitingCalls.decrementAndGet();
        }
    }

    int activeCalls() {
        return activeCalls.get();
    }

    int waitingCalls() {
        return waitingCalls.get();
    }

    private void waitForRatePermit() throws InterruptedException {
        while (true) {
            refillPermits();
            if (storedPermits >= 1.0) {
                storedPermits -= 1.0;
                return;
            }
            long delayNanos = (long) Math.ceil((1.0 - storedPermits) * intervalNanos);
            nanoSleeper.sleep(delayNanos);
            if (Thread.interrupted()) {
                throw new InterruptedException("외부 제공자 호출 대기 중 스레드가 중단되었습니다.");
            }
        }
    }

    private void refillPermits() {
        long now = nanoClock.nanoTime();
        long elapsedNanos = Math.max(0, now - lastRefillAtNanos);
        storedPermits = Math.min(burstCapacity, storedPermits + (double) elapsedNanos / intervalNanos);
        lastRefillAtNanos = now;
    }

    private void release() {
        activeCalls.decrementAndGet();
        concurrentCalls.release();
    }

    public static final class Permit implements AutoCloseable {

        private final ProviderCallGate gate;
        private boolean closed;

        private Permit(ProviderCallGate gate) {
            this.gate = gate;
        }

        @Override
        public void close() {
            if (!closed) {
                closed = true;
                gate.release();
            }
        }
    }

    @FunctionalInterface
    interface NanoClock {
        long nanoTime();
    }

    @FunctionalInterface
    interface NanoSleeper {
        void sleep(long nanos);
    }
}
