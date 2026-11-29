package com.example.infra.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "notification.retry-dispatch")
public record NotificationRetryDispatchProperties(
        int batchSize
) {
}
