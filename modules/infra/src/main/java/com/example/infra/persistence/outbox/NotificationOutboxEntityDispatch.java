package com.example.infra.persistence.outbox;

import jakarta.persistence.Embeddable;
import jakarta.persistence.Embedded;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Embeddable
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class NotificationOutboxEntityDispatch {

    @Embedded
    private NotificationOutboxEntityState state;

    @Embedded
    private NotificationOutboxEntitySchedule schedule;

    private NotificationOutboxEntityDispatch(NotificationOutboxEntityState state, NotificationOutboxEntitySchedule schedule) {
        this.state = state;
        this.schedule = schedule;
    }

    public static NotificationOutboxEntityDispatch from(com.example.domain.notification.outbox.NotificationOutboxDispatch dispatch) {
        return new NotificationOutboxEntityDispatch(
                NotificationOutboxEntityState.from(dispatch.state()),
                NotificationOutboxEntitySchedule.from(dispatch.schedule())
        );
    }

    public com.example.domain.notification.outbox.NotificationOutboxDispatch toDomain() {
        com.example.domain.notification.outbox.NotificationOutboxSchedule restoredSchedule = schedule == null
                ? new com.example.domain.notification.outbox.NotificationOutboxSchedule(null, null, null)
                : schedule.toDomain();
        return new com.example.domain.notification.outbox.NotificationOutboxDispatch(state.toDomain(), restoredSchedule);
    }
}
