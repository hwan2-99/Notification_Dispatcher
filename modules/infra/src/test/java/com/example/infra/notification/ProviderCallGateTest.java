package com.example.infra.notification;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.infra.config.NotificationProviderLimitProperties;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

class ProviderCallGateTest {

    @Test
    void 초당_호출량에_맞춰_호출_시작_간격을_제한한다() throws Exception {
        AtomicLong currentNanos = new AtomicLong();
        ProviderCallGate gate = new ProviderCallGate(
                new NotificationProviderLimitProperties(10, 1),
                new SimpleMeterRegistry(),
                currentNanos::get,
                currentNanos::addAndGet
        );

        try (ProviderCallGate.Permit ignored = gate.acquire()) {
            assertThat(currentNanos).hasValue(0L);
        }
        try (ProviderCallGate.Permit ignored = gate.acquire()) {
            assertThat(currentNanos).hasValue(TimeUnit.MILLISECONDS.toNanos(100));
        }
    }

    @Test
    void 동시_호출_한도를_넘으면_소비자_스레드에_백프레셔를_건다() throws Exception {
        ProviderCallGate gate = new ProviderCallGate(
                new NotificationProviderLimitProperties(1_000_000_000, 1),
                new SimpleMeterRegistry()
        );
        CountDownLatch secondAcquired = new CountDownLatch(1);

        try (ProviderCallGate.Permit ignored = gate.acquire();
             ExecutorService executor = Executors.newSingleThreadExecutor()) {
            Future<?> secondCall = executor.submit(() -> {
                try (ProviderCallGate.Permit secondPermit = gate.acquire()) {
                    secondAcquired.countDown();
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                }
            });

            assertThat(secondAcquired.await(100, TimeUnit.MILLISECONDS)).isFalse();
            assertThat(gate.activeCalls()).isEqualTo(1);
            assertThat(gate.waitingCalls()).isEqualTo(1);
            secondCall.cancel(true);
        }
    }
}
