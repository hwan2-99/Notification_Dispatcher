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

    private NotificationRetryValue(int retryCount, String lastError, LocalDateTime lastAttemptAt, LocalDateTime nextRetryAt) {
        this.retryCount = retryCount;
        this.lastError = lastError;
        this.lastAttemptAt = lastAttemptAt;
        this.nextRetryAt = nextRetryAt;
    }

    public static NotificationRetryValue from(NotificationRetry notificationRetry) {
        return new NotificationRetryValue(notificationRetry.getRetryCount(), notificationRetry.getLastError(), notificationRetry.getLastAttemptAt(), notificationRetry.getNextRetryAt());
    }

    public static NotificationRetryValue initial() {
        return new NotificationRetryValue(0, null, null, null);
    }
}
