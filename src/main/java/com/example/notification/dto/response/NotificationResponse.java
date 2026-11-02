package com.example.notification.dto.response;

import com.example.notification.domain.Notification;
import com.example.notification.domain.NotificationChannel;
import com.example.notification.domain.NotificationStatus;
import java.time.LocalDateTime;
import java.util.Objects;

public record NotificationResponse(
        Long id,
        String requestId,
        String recipient,
        NotificationChannel channel,
        String title,
        String content,
        NotificationStatus status,
        LocalDateTime requestedAt,
        LocalDateTime sentAt
) {

    public static NotificationResponse from(Notification notification) {
        Objects.requireNonNull(notification, "notification은 필수입니다.");
        return new NotificationResponse(notification.getId(), notification.getRequestId(), notification.getRecipient(),
                notification.getChannel(), notification.getTitle(), notification.getContent(), notification.getStatus(),
                notification.getNotificationDate().getRequestedAt(), notification.getNotificationDate().getSentAt());
    }
}
