package com.example.infra.notification.dto;

import com.example.domain.notification.entity.Notification;
import java.util.Map;

public record MockSendRequest(
        String requestId,
        String channelType,
        String receiver,
        String message,
        Map<String, Object> metadata
) {

    public static MockSendRequest from(Notification notification) {
        return new MockSendRequest(notification.getRequestId(), notification.getChannel().name(), notification.getRecipient(), notification.getContent(), Map.of());
    }
}
