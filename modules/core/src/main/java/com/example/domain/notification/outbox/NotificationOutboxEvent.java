package com.example.domain.notification.outbox;

public record NotificationOutboxEvent(
        String eventId,
        String requestId,
        String eventType
) {

    public NotificationOutboxEvent {
        if (eventId == null || eventId.isBlank()) {
            throw new IllegalArgumentException("eventId는 필수입니다.");
        }
        if (requestId == null || requestId.isBlank()) {
            throw new IllegalArgumentException("requestId는 필수입니다.");
        }
        if (eventType == null || eventType.isBlank()) {
            throw new IllegalArgumentException("eventType은 필수입니다.");
        }
    }
}
