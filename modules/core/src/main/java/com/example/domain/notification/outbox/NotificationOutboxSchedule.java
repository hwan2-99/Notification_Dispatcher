package com.example.domain.notification.outbox;

import java.time.LocalDateTime;

public record NotificationOutboxSchedule(
        LocalDateTime nextAttemptAt,
        LocalDateTime publishedAt,
        LocalDateTime processingStartedAt
) {
}
