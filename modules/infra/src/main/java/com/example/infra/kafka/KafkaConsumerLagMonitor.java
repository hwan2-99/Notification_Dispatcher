package com.example.infra.kafka;

import com.example.infra.config.KafkaConfig;
import com.example.infra.config.NotificationKafkaLagProperties;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@ConditionalOnProperty(prefix = "notification.kafka.lag", name = "enabled", havingValue = "true", matchIfMissing = true)
public class KafkaConsumerLagMonitor {

    private final KafkaConsumerLagReader lagReader;
    private final NotificationKafkaLagProperties properties;
    private final String consumerGroup;
    private final AtomicLong totalLag = new AtomicLong();
    private final AtomicLong maxPartitionLag = new AtomicLong();
    private final AtomicInteger stateCode = new AtomicInteger(LagState.UNAVAILABLE.code);
    private final Counter warningTransitions;
    private final Counter criticalTransitions;
    private LagState currentState = LagState.UNAVAILABLE;
    private boolean measurementAttempted;

    public KafkaConsumerLagMonitor(
            KafkaConsumerLagReader lagReader,
            NotificationKafkaLagProperties properties,
            MeterRegistry meterRegistry,
            @Value("${spring.kafka.consumer.group-id:notification-service}") String consumerGroup
    ) {
        this.lagReader = lagReader;
        this.properties = properties;
        this.consumerGroup = consumerGroup;
        Gauge.builder("notification.kafka.consumer.lag.total", totalLag, AtomicLong::get)
                .description("알림 Kafka Consumer group의 전체 lag")
                .register(meterRegistry);
        Gauge.builder("notification.kafka.consumer.lag.max", maxPartitionLag, AtomicLong::get)
                .description("알림 Kafka Consumer group의 파티션별 최대 lag")
                .register(meterRegistry);
        Gauge.builder("notification.kafka.consumer.lag.state", stateCode, AtomicInteger::get)
                .description("Kafka lag 상태: unavailable=-1, healthy=0, warning=1, critical=2")
                .register(meterRegistry);
        warningTransitions = Counter.builder("notification.kafka.consumer.lag.threshold.transitions")
                .tag("level", "warning")
                .register(meterRegistry);
        criticalTransitions = Counter.builder("notification.kafka.consumer.lag.threshold.transitions")
                .tag("level", "critical")
                .register(meterRegistry);
    }

    @Scheduled(
            fixedDelayString = "${notification.kafka.lag.check-interval:10s}",
            initialDelayString = "${notification.kafka.lag.initial-delay:10s}"
    )
    public void measure() {
        try {
            KafkaConsumerLagSnapshot snapshot = lagReader.read(consumerGroup, KafkaConfig.NOTIFICATION_REQUESTED_TOPIC);
            totalLag.set(snapshot.totalLag());
            maxPartitionLag.set(snapshot.maxPartitionLag());
            transitionTo(classify(snapshot.totalLag()), snapshot);
        } catch (RuntimeException exception) {
            transitionToUnavailable(exception);
        }
    }

    LagState currentState() {
        return currentState;
    }

    private LagState classify(long lag) {
        if (lag >= properties.criticalThreshold()) {
            return LagState.CRITICAL;
        }
        if (lag >= properties.warningThreshold()) {
            return LagState.WARNING;
        }
        return LagState.HEALTHY;
    }

    private void transitionTo(LagState nextState, KafkaConsumerLagSnapshot snapshot) {
        LagState previousState = currentState;
        measurementAttempted = true;
        currentState = nextState;
        stateCode.set(nextState.code);
        if (previousState == nextState) {
            return;
        }
        if (nextState == LagState.CRITICAL) {
            criticalTransitions.increment();
            log.error("Kafka Consumer lag 위험 임계치 도달. consumerGroup={}, totalLag={}, maxPartitionLag={}, partitions={}, criticalThreshold={}", consumerGroup, snapshot.totalLag(), snapshot.maxPartitionLag(), snapshot.partitionCount(), properties.criticalThreshold());
            return;
        }
        if (nextState == LagState.WARNING) {
            warningTransitions.increment();
            log.warn("Kafka Consumer lag 경고 임계치 도달. consumerGroup={}, totalLag={}, maxPartitionLag={}, partitions={}, warningThreshold={}", consumerGroup, snapshot.totalLag(), snapshot.maxPartitionLag(), snapshot.partitionCount(), properties.warningThreshold());
            return;
        }
        log.info("Kafka Consumer lag 정상화. consumerGroup={}, previousState={}, totalLag={}, maxPartitionLag={}", consumerGroup, previousState, snapshot.totalLag(), snapshot.maxPartitionLag());
    }

    private void transitionToUnavailable(RuntimeException exception) {
        if (!measurementAttempted || currentState != LagState.UNAVAILABLE) {
            log.error("Kafka Consumer lag 관측 실패. consumerGroup={}", consumerGroup, exception);
        }
        measurementAttempted = true;
        currentState = LagState.UNAVAILABLE;
        stateCode.set(LagState.UNAVAILABLE.code);
    }

    enum LagState {
        UNAVAILABLE(-1),
        HEALTHY(0),
        WARNING(1),
        CRITICAL(2);

        private final int code;

        LagState(int code) {
            this.code = code;
        }
    }
}
