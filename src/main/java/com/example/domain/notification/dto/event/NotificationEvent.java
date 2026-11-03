package com.example.domain.notification.dto.event;

import com.example.domain.notification.entity.Notification;
import com.example.domain.notification.entity.NotificationChannel;
import java.time.LocalDateTime;
import java.util.Objects;

public record NotificationEvent(
        String requestId,
        String recipient,
        NotificationChannel channel,
        String title,
        String content,
        LocalDateTime requestedAt
) {

    public static NotificationEvent from(Notification notification) {
        Objects.requireNonNull(notification, "notification은 필수입니다.");
        return new NotificationEvent(notification.getRequestId(), notification.getRecipient(), notification.getChannel(), notification.getTitle(), notification.getContent(), notification.getNotificationDate().getRequestedAt());
    }
}
