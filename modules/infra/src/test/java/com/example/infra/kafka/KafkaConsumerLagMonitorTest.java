package com.example.infra.kafka;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import com.example.infra.config.KafkaConfig;
import com.example.infra.config.NotificationKafkaLagProperties;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Duration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class KafkaConsumerLagMonitorTest {

    @Mock
    private KafkaConsumerLagReader lagReader;

    private SimpleMeterRegistry meterRegistry;
    private KafkaConsumerLagMonitor monitor;

    @BeforeEach
    void setUp() {
        meterRegistry = new SimpleMeterRegistry();
        monitor = new KafkaConsumerLagMonitor(
                lagReader,
                new NotificationKafkaLagProperties(100, 500, Duration.ofSeconds(1)),
                meterRegistry,
                "notification-service"
        );
    }

    @Test
    void 전체_lag와_파티션별_최대_lag를_게이지로_관측한다() {
        when(lagReader.read("notification-service", KafkaConfig.NOTIFICATION_REQUESTED_TOPIC))
                .thenReturn(new KafkaConsumerLagSnapshot(42, 20, 3));

        monitor.measure();

        assertThat(meterRegistry.get("notification.kafka.consumer.lag.total").gauge().value()).isEqualTo(42);
        assertThat(meterRegistry.get("notification.kafka.consumer.lag.max").gauge().value()).isEqualTo(20);
        assertThat(monitor.currentState()).isEqualTo(KafkaConsumerLagMonitor.LagState.HEALTHY);
    }

    @Test
    void lag가_임계치를_넘으면_경고와_위험_상태로_전환한다() {
        when(lagReader.read("notification-service", KafkaConfig.NOTIFICATION_REQUESTED_TOPIC))
                .thenReturn(new KafkaConsumerLagSnapshot(100, 80, 3))
                .thenReturn(new KafkaConsumerLagSnapshot(500, 300, 3));

        monitor.measure();
        assertThat(monitor.currentState()).isEqualTo(KafkaConsumerLagMonitor.LagState.WARNING);
        assertThat(meterRegistry.get("notification.kafka.consumer.lag.threshold.transitions")
                .tag("level", "warning").counter().count()).isEqualTo(1);

        monitor.measure();
        assertThat(monitor.currentState()).isEqualTo(KafkaConsumerLagMonitor.LagState.CRITICAL);
        assertThat(meterRegistry.get("notification.kafka.consumer.lag.threshold.transitions")
                .tag("level", "critical").counter().count()).isEqualTo(1);
    }

    @Test
    void lag_조회에_실패하면_관측_불가_상태로_전환한다() {
        when(lagReader.read("notification-service", KafkaConfig.NOTIFICATION_REQUESTED_TOPIC))
                .thenReturn(new KafkaConsumerLagSnapshot(0, 0, 3))
                .thenThrow(new IllegalStateException("Kafka unavailable"));

        monitor.measure();
        monitor.measure();

        assertThat(monitor.currentState()).isEqualTo(KafkaConsumerLagMonitor.LagState.UNAVAILABLE);
        assertThat(meterRegistry.get("notification.kafka.consumer.lag.state").gauge().value()).isEqualTo(-1);
    }
}
