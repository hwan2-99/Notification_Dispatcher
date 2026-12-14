package com.example.infra.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "notification.retention")
public record NotificationRetentionProperties(
        Duration retentionPeriod,
        int batchSize,
        int maxBatchesPerRun
) {
}
