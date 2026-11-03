package com.example.domain.notification.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.time.LocalDateTime;
import java.util.Objects;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Embeddable
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class NotificationDate {

    @Column(nullable = false, updatable = false)
    private LocalDateTime requestedAt;

    @Column
    private LocalDateTime sentAt;

    private NotificationDate(LocalDateTime requestedAt) {
        this.requestedAt = Objects.requireNonNull(requestedAt, "requestedAt은 필수입니다.");
    }

    static NotificationDate create(LocalDateTime requestedAt) {
        return new NotificationDate(requestedAt);
    }

    void markAsSent(LocalDateTime sentAt) {
        this.sentAt = Objects.requireNonNull(sentAt, "sentAt은 필수입니다.");
    }
}
