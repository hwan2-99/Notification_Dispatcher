package com.example.domain.notification.entity;

import java.time.LocalDateTime;
import java.util.Objects;
import lombok.Getter;

@Getter
public class NotificationDate {

    private final LocalDateTime requestedAt;
    private LocalDateTime sentAt;

    private NotificationDate(LocalDateTime requestedAt, LocalDateTime sentAt) {
        this.requestedAt = Objects.requireNonNull(requestedAt, "requestedAt은 필수입니다.");
        this.sentAt = sentAt;
    }

    static NotificationDate create(LocalDateTime requestedAt) {
        return new NotificationDate(requestedAt, null);
    }

    static NotificationDate restore(LocalDateTime requestedAt, LocalDateTime sentAt) {
        return new NotificationDate(requestedAt, sentAt);
    }

    void markAsSent(LocalDateTime sentAt) {
        this.sentAt = Objects.requireNonNull(sentAt, "sentAt은 필수입니다.");
    }
}
