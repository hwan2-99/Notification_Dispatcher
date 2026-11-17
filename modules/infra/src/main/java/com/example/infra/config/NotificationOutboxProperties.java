package com.example.infra.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "notification.outbox")
public record NotificationOutboxProperties(
        Duration processingTimeout,
        Duration retryDelay,
        Duration publishTimeout,
        int batchSize,
        int maxAttempts
) {
}
