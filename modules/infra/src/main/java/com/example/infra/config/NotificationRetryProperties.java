package com.example.infra.config;

import java.time.Duration;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "notification.retry")
public record NotificationRetryProperties(
        int maxCount,
        List<Duration> delays
) {
}
