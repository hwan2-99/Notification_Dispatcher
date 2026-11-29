package com.example.domain.notification.application;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

public class NotificationRetryPolicy {

    private final int maxRetryCount;
    private final List<Duration> retryDelays;

    public NotificationRetryPolicy(int maxRetryCount, List<Duration> retryDelays) {
        if (maxRetryCount < 1) {
            throw new IllegalArgumentException("maxRetryCount는 1 이상이어야 합니다.");
        }
        if (retryDelays == null || retryDelays.size() < maxRetryCount) {
            throw new IllegalArgumentException("재시도 횟수만큼 retryDelays가 필요합니다.");
        }
        if (retryDelays.stream().anyMatch(delay -> delay == null || delay.isNegative() || delay.isZero())) {
            throw new IllegalArgumentException("retryDelays는 0보다 커야 합니다.");
        }
        this.maxRetryCount = maxRetryCount;
        this.retryDelays = List.copyOf(retryDelays);
    }

    public boolean isExhausted(int retryCount) {
        return retryCount >= maxRetryCount;
    }

    public LocalDateTime nextRetryAt(int retryCount, LocalDateTime attemptedAt) {
        return nextRetryAt(retryCount, attemptedAt, null);
    }

    public LocalDateTime nextRetryAt(int retryCount, LocalDateTime attemptedAt, Duration retryAfter) {
        if (isExhausted(retryCount)) {
            throw new IllegalStateException("최대 재시도 횟수를 초과했습니다.");
        }
        Duration retryDelay = retryAfter == null ? retryDelays.get(retryCount) : retryAfter;
        if (retryDelay.isZero() || retryDelay.isNegative()) {
            throw new IllegalArgumentException("retryAfter는 0보다 커야 합니다.");
        }
        return attemptedAt.plus(retryDelay);
    }
}
