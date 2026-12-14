package com.example.domain.notification.application;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Objects;

public record NotificationCursor(
        LocalDate baseDate,
        LocalDateTime lastRequestedAt,
        Long lastId
) {

    public NotificationCursor {
        Objects.requireNonNull(baseDate, "baseDate는 필수입니다.");
        Objects.requireNonNull(lastRequestedAt, "lastRequestedAt은 필수입니다.");
        if (lastId == null || lastId <= 0) {
            throw new IllegalArgumentException("lastId는 0보다 커야 합니다.");
        }
    }
}
