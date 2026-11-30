package com.example.domain.notification.application;

import com.example.domain.notification.entity.Notification;
import com.example.domain.notification.entity.NotificationChannel;
import com.example.domain.notification.entity.NotificationStatus;
import java.time.LocalDateTime;
import java.util.Objects;

public record NotificationHistoryItem(
        Long id,
        String requestId,
        String recipient,
        NotificationChannel channel,
        String title,
        String content,
        NotificationStatus status,
        DeliveryResult deliveryResult,
        LocalDateTime requestedAt,
        LocalDateTime sentAt
) {

    public static NotificationHistoryItem from(Notification notification) {
        Objects.requireNonNull(notification, "notification은 필수입니다.");
        return new NotificationHistoryItem(
                notification.getId(),
                notification.getRequestId(),
                notification.getRecipient(),
                notification.getChannel(),
                notification.getTitle(),
                notification.getContent(),
                notification.getStatus(),
                DeliveryResult.from(notification.getStatus()),
                notification.getNotificationDate().getRequestedAt(),
                notification.getNotificationDate().getSentAt()
        );
    }
}
