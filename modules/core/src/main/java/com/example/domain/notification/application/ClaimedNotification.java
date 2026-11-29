package com.example.domain.notification.application;

import com.example.domain.notification.entity.Notification;
import java.util.Objects;

public record ClaimedNotification(
        Notification notification,
        String processingAttemptId
) {

    public ClaimedNotification {
        Objects.requireNonNull(notification, "notification은 필수입니다.");
        if (processingAttemptId == null || processingAttemptId.isBlank()) {
            throw new IllegalArgumentException("processingAttemptId는 필수입니다.");
        }
    }
}
