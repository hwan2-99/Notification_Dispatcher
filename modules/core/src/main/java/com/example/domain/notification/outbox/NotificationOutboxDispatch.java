package com.example.domain.notification.outbox;

import java.time.LocalDateTime;
import java.util.Objects;

public record NotificationOutboxDispatch(
        NotificationOutboxState state,
        NotificationOutboxSchedule schedule
) {

    public NotificationOutboxDispatch {
        Objects.requireNonNull(state, "state는 필수입니다.");
        Objects.requireNonNull(schedule, "schedule은 필수입니다.");
    }

    public static NotificationOutboxDispatch pending(LocalDateTime nextAttemptAt) {
        Objects.requireNonNull(nextAttemptAt, "nextAttemptAt은 필수입니다.");
        return new NotificationOutboxDispatch(
                new NotificationOutboxState(NotificationOutboxStatus.PENDING, 0, null),
                new NotificationOutboxSchedule(nextAttemptAt, null, null)
        );
    }
}
