package com.example.domain.notification.outbox;

import java.time.LocalDateTime;
import java.util.Objects;
import java.util.UUID;

public record NotificationOutbox(
        Long id,
        NotificationOutboxEvent event,
        NotificationOutboxDispatch dispatch
) {

    public static final String NOTIFICATION_REQUESTED = "NOTIFICATION_REQUESTED";

    public NotificationOutbox {
        Objects.requireNonNull(event, "event는 필수입니다.");
        Objects.requireNonNull(dispatch, "dispatch는 필수입니다.");
    }

    public static NotificationOutbox pending(String requestId, LocalDateTime nextAttemptAt) {
        NotificationOutboxEvent event = new NotificationOutboxEvent(UUID.randomUUID().toString(), requestId, NOTIFICATION_REQUESTED);
        return new NotificationOutbox(null, event, NotificationOutboxDispatch.pending(nextAttemptAt));
    }
}
