package com.example.infra.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "notification.kafka.lag")
public record NotificationKafkaLagProperties(
        long warningThreshold,
        long criticalThreshold,
        Duration requestTimeout
) {

    public NotificationKafkaLagProperties {
        if (warningThreshold < 1) {
            throw new IllegalArgumentException("Kafka lag 경고 임계치는 1 이상이어야 합니다.");
        }
        if (criticalThreshold <= warningThreshold) {
            throw new IllegalArgumentException("Kafka lag 위험 임계치는 경고 임계치보다 커야 합니다.");
        }
        if (requestTimeout == null || requestTimeout.isZero() || requestTimeout.isNegative()) {
            throw new IllegalArgumentException("Kafka lag 조회 제한시간은 0보다 커야 합니다.");
        }
    }
}
