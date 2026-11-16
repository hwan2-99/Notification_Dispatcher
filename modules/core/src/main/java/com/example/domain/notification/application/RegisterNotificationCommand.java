package com.example.domain.notification.application;

import com.example.domain.notification.entity.NotificationChannel;

public record RegisterNotificationCommand(
        String requestId,
        String recipient,
        NotificationChannel channel,
        String title,
        String content
) {
}
