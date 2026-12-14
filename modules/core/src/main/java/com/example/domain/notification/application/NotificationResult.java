package com.example.domain.notification.application;

import com.example.domain.notification.entity.Notification;
import com.example.domain.notification.entity.NotificationChannel;
import com.example.domain.notification.entity.NotificationStatus;
import java.time.LocalDateTime;
import java.util.Objects;

public record NotificationResult(
        Long id,
        String requestId,
        String requesterId,
        String recipient,
        NotificationChannel channel,
        String title,
        String content,
        NotificationStatus status,
        LocalDateTime requestedAt,
        LocalDateTime sentAt,
        int retryCount,
        String lastError,
        LocalDateTime lastAttemptAt,
        LocalDateTime nextRetryAt,
        LocalDateTime processingStartedAt
) {

    public NotificationResult(Long id, String requestId, String requesterId, String recipient, NotificationChannel channel, String title, String content, NotificationStatus status, LocalDateTime requestedAt, LocalDateTime sentAt) {
        this(id, requestId, requesterId, recipient, channel, title, content, status, requestedAt, sentAt, 0, null, null, null, null);
    }

    public static NotificationResult from(Notification notification) {
        Objects.requireNonNull(notification, "notification은 필수입니다.");
        return new NotificationResult(notification.getId(), notification.getRequestId(), notification.getRequesterId(), notification.getRecipient(), notification.getChannel(), notification.getTitle(), notification.getContent(), notification.getStatus(), notification.getNotificationDate().getRequestedAt(), notification.getNotificationDate().getSentAt(), notification.getNotificationRetry().getRetryCount(), notification.getNotificationRetry().getLastError(), notification.getNotificationRetry().getLastAttemptAt(), notification.getNotificationRetry().getNextRetryAt(), notification.getNotificationRetry().getProcessingStartedAt());
    }
}
