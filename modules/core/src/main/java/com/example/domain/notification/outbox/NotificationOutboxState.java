package com.example.domain.notification.outbox;

import java.util.Objects;

public record NotificationOutboxState(
        NotificationOutboxStatus status,
        int attemptCount,
        String lastError
) {

    public NotificationOutboxState {
        Objects.requireNonNull(status, "status는 필수입니다.");
        if (attemptCount < 0) {
            throw new IllegalArgumentException("attemptCount는 0 이상이어야 합니다.");
        }
    }
}
