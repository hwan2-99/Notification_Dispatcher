package com.example.infra.persistence.outbox;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Embeddable
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class NotificationOutboxEntityEvent {

    @Column(name = "event_id", nullable = false, updatable = false, length = 36)
    private String eventId;

    @Column(name = "request_id", nullable = false, updatable = false, length = 100)
    private String requestId;

    @Column(name = "event_type", nullable = false, updatable = false, length = 50)
    private String eventType;

    private NotificationOutboxEntityEvent(String eventId, String requestId, String eventType) {
        this.eventId = eventId;
        this.requestId = requestId;
        this.eventType = eventType;
    }

    public static NotificationOutboxEntityEvent from(com.example.domain.notification.outbox.NotificationOutboxEvent event) {
        return new NotificationOutboxEntityEvent(event.eventId(), event.requestId(), event.eventType());
    }

    public com.example.domain.notification.outbox.NotificationOutboxEvent toDomain() {
        return new com.example.domain.notification.outbox.NotificationOutboxEvent(eventId, requestId, eventType);
    }
}
