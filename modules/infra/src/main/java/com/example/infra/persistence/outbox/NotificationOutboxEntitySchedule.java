package com.example.infra.persistence.outbox;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Embeddable
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class NotificationOutboxEntitySchedule {

    @Column(name = "next_attempt_at")
    private LocalDateTime nextAttemptAt;

    @Column(name = "published_at")
    private LocalDateTime publishedAt;

    @Column(name = "processing_started_at")
    private LocalDateTime processingStartedAt;

    private NotificationOutboxEntitySchedule(LocalDateTime nextAttemptAt, LocalDateTime publishedAt, LocalDateTime processingStartedAt) {
        this.nextAttemptAt = nextAttemptAt;
        this.publishedAt = publishedAt;
        this.processingStartedAt = processingStartedAt;
    }

    public static NotificationOutboxEntitySchedule from(com.example.domain.notification.outbox.NotificationOutboxSchedule schedule) {
        return new NotificationOutboxEntitySchedule(schedule.nextAttemptAt(), schedule.publishedAt(), schedule.processingStartedAt());
    }

    public com.example.domain.notification.outbox.NotificationOutboxSchedule toDomain() {
        return new com.example.domain.notification.outbox.NotificationOutboxSchedule(nextAttemptAt, publishedAt, processingStartedAt);
    }
}
