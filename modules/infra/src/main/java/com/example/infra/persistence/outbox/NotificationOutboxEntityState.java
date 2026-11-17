package com.example.infra.persistence.outbox;

import com.example.domain.notification.outbox.NotificationOutboxStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Embeddable
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class NotificationOutboxEntityState {

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private NotificationOutboxStatus status;

    @Column(name = "attempt_count", nullable = false)
    private int attemptCount;

    @Column(name = "last_error", length = 1_000)
    private String lastError;

    private NotificationOutboxEntityState(NotificationOutboxStatus status, int attemptCount, String lastError) {
        this.status = status;
        this.attemptCount = attemptCount;
        this.lastError = lastError;
    }

    public static NotificationOutboxEntityState from(com.example.domain.notification.outbox.NotificationOutboxState state) {
        return new NotificationOutboxEntityState(state.status(), state.attemptCount(), state.lastError());
    }

    public com.example.domain.notification.outbox.NotificationOutboxState toDomain() {
        return new com.example.domain.notification.outbox.NotificationOutboxState(status, attemptCount, lastError);
    }
}
