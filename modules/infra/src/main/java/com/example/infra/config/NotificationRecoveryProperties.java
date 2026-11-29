package com.example.infra.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "notification.recovery")
public record NotificationRecoveryProperties(
        Duration processingTimeout,
        int batchSize
) {
}
