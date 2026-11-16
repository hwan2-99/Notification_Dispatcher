package com.example.infra.persistence.notification;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Embeddable
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class NotificationDateValue {

    @Column(nullable = false, updatable = false)
    private LocalDateTime requestedAt;

    @Column
    private LocalDateTime sentAt;

    private NotificationDateValue(LocalDateTime requestedAt, LocalDateTime sentAt) {
        this.requestedAt = requestedAt;
        this.sentAt = sentAt;
    }

    public static NotificationDateValue of(LocalDateTime requestedAt, LocalDateTime sentAt) {
        return new NotificationDateValue(requestedAt, sentAt);
    }
}
