package com.example.infra.persistence.notification;

import com.example.domain.notification.entity.NotificationRetry;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Embeddable
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class NotificationRetryValue {

    @Column(name = "retry_count", nullable = false)
    private int retryCount;

    @Column(name = "last_error", length = 1_000)
    private String lastError;

    @Column(name = "last_attempt_at")
    private LocalDateTime lastAttemptAt;

    @Column(name = "next_retry_at")
    private LocalDateTime nextRetryAt;

    @Column(name = "processing_started_at")
    private LocalDateTime processingStartedAt;

    @Column(name = "server_directed_retry", nullable = false, columnDefinition = "boolean default false")
    private boolean serverDirectedRetry;

    private NotificationRetryValue(int retryCount, String lastError, LocalDateTime lastAttemptAt, LocalDateTime nextRetryAt, LocalDateTime processingStartedAt, boolean serverDirectedRetry) {
        this.retryCount = retryCount;
        this.lastError = lastError;
        this.lastAttemptAt = lastAttemptAt;
        this.nextRetryAt = nextRetryAt;
        this.processingStartedAt = processingStartedAt;
        this.serverDirectedRetry = serverDirectedRetry;
    }

    public static NotificationRetryValue from(NotificationRetry notificationRetry) {
        return new NotificationRetryValue(notificationRetry.getRetryCount(), notificationRetry.getLastError(), notificationRetry.getLastAttemptAt(), notificationRetry.getNextRetryAt(), notificationRetry.getProcessingStartedAt(), notificationRetry.isServerDirectedRetry());
    }

    public static NotificationRetryValue initial() {
        return new NotificationRetryValue(0, null, null, null, null, false);
    }
}
