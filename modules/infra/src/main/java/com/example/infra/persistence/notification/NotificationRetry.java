package com.example.infra.persistence.notification;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Embeddable
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class NotificationRetry {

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

    @Column(name = "processing_attempt_id", length = 36)
    private String processingAttemptId;

    @Column(name = "server_directed_retry", nullable = false, columnDefinition = "boolean default false")
    private boolean serverDirectedRetry;

    private NotificationRetry(int retryCount, String lastError, LocalDateTime lastAttemptAt, LocalDateTime nextRetryAt, LocalDateTime processingStartedAt, String processingAttemptId, boolean serverDirectedRetry) {
        this.retryCount = retryCount;
        this.lastError = lastError;
        this.lastAttemptAt = lastAttemptAt;
        this.nextRetryAt = nextRetryAt;
        this.processingStartedAt = processingStartedAt;
        this.processingAttemptId = processingAttemptId;
        this.serverDirectedRetry = serverDirectedRetry;
    }

    public static NotificationRetry from(com.example.domain.notification.entity.NotificationRetry retry) {
        return new NotificationRetry(retry.getRetryCount(), retry.getLastError(), retry.getLastAttemptAt(), retry.getNextRetryAt(), retry.getProcessingStartedAt(), retry.getProcessingAttemptId(), retry.isServerDirectedRetry());
    }

    public static NotificationRetry initial() {
        return new NotificationRetry(0, null, null, null, null, null, false);
    }
}
