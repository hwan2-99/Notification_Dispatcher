package com.example.domain.notification.entity;

import java.time.LocalDateTime;
import lombok.Getter;

@Getter
public class NotificationRetry {

    private int retryCount;
    private String lastError;
    private LocalDateTime lastAttemptAt;
    private LocalDateTime nextRetryAt;

    private NotificationRetry(int retryCount, String lastError, LocalDateTime lastAttemptAt, LocalDateTime nextRetryAt) {
        if (retryCount < 0) {
            throw new IllegalArgumentException("retryCount는 0 이상이어야 합니다.");
        }
        this.retryCount = retryCount;
        this.lastError = lastError;
        this.lastAttemptAt = lastAttemptAt;
        this.nextRetryAt = nextRetryAt;
    }

    public static NotificationRetry init() {
        return new NotificationRetry(0, null, null, null);
    }

    public static NotificationRetry restore(int retryCount, String lastError, LocalDateTime lastAttemptAt, LocalDateTime nextRetryAt) {
        return new NotificationRetry(retryCount, lastError, lastAttemptAt, nextRetryAt);
    }

    public void recordRetry(String error, LocalDateTime attemptedAt, LocalDateTime retryAt) {
        validateError(error);
        validateAttemptedAt(attemptedAt);
        if (retryAt == null || !retryAt.isAfter(attemptedAt)) {
            throw new IllegalArgumentException("nextRetryAt은 lastAttemptAt 이후여야 합니다.");
        }
        retryCount++;
        lastError = error;
        lastAttemptAt = attemptedAt;
        nextRetryAt = retryAt;
    }

    public void recordTerminalFailure(String error, LocalDateTime attemptedAt) {
        validateError(error);
        validateAttemptedAt(attemptedAt);
        lastError = error;
        lastAttemptAt = attemptedAt;
        nextRetryAt = null;
    }

    public void clearSchedule() {
        nextRetryAt = null;
    }

    private void validateError(String error) {
        if (error == null || error.isBlank()) {
            throw new IllegalArgumentException("lastError는 필수입니다.");
        }
    }

    private void validateAttemptedAt(LocalDateTime attemptedAt) {
        if (attemptedAt == null) {
            throw new NullPointerException("lastAttemptAt은 필수입니다.");
        }
    }
}
