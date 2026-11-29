package com.example.domain.notification.entity;

import java.time.LocalDateTime;
import lombok.Getter;

@Getter
public class NotificationRetry {

    private int retryCount;
    private String lastError;
    private LocalDateTime lastAttemptAt;
    private LocalDateTime nextRetryAt;
    private LocalDateTime processingStartedAt;
    private String processingAttemptId;
    private boolean serverDirectedRetry;

    private NotificationRetry(int retryCount, String lastError, LocalDateTime lastAttemptAt, LocalDateTime nextRetryAt, LocalDateTime processingStartedAt, String processingAttemptId, boolean serverDirectedRetry) {
        if (retryCount < 0) {
            throw new IllegalArgumentException("retryCount는 0 이상이어야 합니다.");
        }
        this.retryCount = retryCount;
        this.lastError = lastError;
        this.lastAttemptAt = lastAttemptAt;
        this.nextRetryAt = nextRetryAt;
        this.processingStartedAt = processingStartedAt;
        this.processingAttemptId = processingAttemptId;
        this.serverDirectedRetry = serverDirectedRetry;
    }

    public static NotificationRetry init() {
        return new NotificationRetry(0, null, null, null, null, null, false);
    }

    public static NotificationRetry restore(int retryCount, String lastError, LocalDateTime lastAttemptAt, LocalDateTime nextRetryAt) {
        return restore(retryCount, lastError, lastAttemptAt, nextRetryAt, null);
    }

    public static NotificationRetry restore(int retryCount, String lastError, LocalDateTime lastAttemptAt, LocalDateTime nextRetryAt, LocalDateTime processingStartedAt) {
        return restore(retryCount, lastError, lastAttemptAt, nextRetryAt, processingStartedAt, false);
    }

    public static NotificationRetry restore(int retryCount, String lastError, LocalDateTime lastAttemptAt, LocalDateTime nextRetryAt, LocalDateTime processingStartedAt, boolean serverDirectedRetry) {
        return restore(retryCount, lastError, lastAttemptAt, nextRetryAt, processingStartedAt, null, serverDirectedRetry);
    }

    public static NotificationRetry restore(int retryCount, String lastError, LocalDateTime lastAttemptAt, LocalDateTime nextRetryAt, LocalDateTime processingStartedAt, String processingAttemptId, boolean serverDirectedRetry) {
        return new NotificationRetry(retryCount, lastError, lastAttemptAt, nextRetryAt, processingStartedAt, processingAttemptId, serverDirectedRetry);
    }

    public void recordRetry(String error, LocalDateTime attemptedAt, LocalDateTime retryAt) {
        recordRetry(error, attemptedAt, retryAt, false);
    }

    public void recordRetry(String error, LocalDateTime attemptedAt, LocalDateTime retryAt, boolean serverDirectedRetry) {
        validateError(error);
        validateAttemptedAt(attemptedAt);
        if (retryAt == null || !retryAt.isAfter(attemptedAt)) {
            throw new IllegalArgumentException("nextRetryAt은 lastAttemptAt 이후여야 합니다.");
        }
        retryCount++;
        lastError = error;
        lastAttemptAt = attemptedAt;
        nextRetryAt = retryAt;
        processingStartedAt = null;
        processingAttemptId = null;
        this.serverDirectedRetry = serverDirectedRetry;
    }

    public void recordTerminalFailure(String error, LocalDateTime attemptedAt) {
        validateError(error);
        validateAttemptedAt(attemptedAt);
        lastError = error;
        lastAttemptAt = attemptedAt;
        nextRetryAt = null;
        processingStartedAt = null;
        processingAttemptId = null;
        serverDirectedRetry = false;
    }

    public void completeProcessing() {
        nextRetryAt = null;
        processingStartedAt = null;
        processingAttemptId = null;
        serverDirectedRetry = false;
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
