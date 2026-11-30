package com.example.api.notification.dto;

import com.example.domain.notification.application.DeliveryResult;
import com.example.domain.notification.application.NotificationHistoryItem;
import com.example.domain.notification.entity.NotificationChannel;
import com.example.domain.notification.entity.NotificationStatus;
import java.time.LocalDateTime;

public record NotificationHistoryItemResponse(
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

    public static NotificationHistoryItemResponse from(NotificationHistoryItem item) {
        return new NotificationHistoryItemResponse(
                item.requestId(),
                item.recipient(),
                item.channel(),
                item.title(),
                item.content(),
                item.status(),
                item.deliveryResult(),
                item.requestedAt(),
                item.sentAt()
        );
    }
}
