package com.example.infra.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "notification.sender.limit")
public record NotificationProviderLimitProperties(
        int requestsPerSecond,
        int maxConcurrentCalls
) {

    public NotificationProviderLimitProperties {
        if (requestsPerSecond < 1) {
            throw new IllegalArgumentException("외부 제공자 초당 호출 제한은 1 이상이어야 합니다.");
        }
        if (maxConcurrentCalls < 1) {
            throw new IllegalArgumentException("외부 제공자 동시 호출 제한은 1 이상이어야 합니다.");
        }
    }
}
