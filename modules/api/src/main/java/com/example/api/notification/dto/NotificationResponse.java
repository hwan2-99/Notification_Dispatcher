package com.example.api.notification.dto;

import com.example.domain.notification.application.NotificationResult;
import com.example.domain.notification.entity.NotificationChannel;
import com.example.domain.notification.entity.NotificationStatus;
import java.time.LocalDateTime;
import java.util.Objects;

public record NotificationResponse(
        Long id,
        String requestId,
        String requesterId,
        String recipient,
        NotificationChannel channel,
        String title,
        String content,
        NotificationStatus status,
        LocalDateTime requestedAt,
        LocalDateTime sentAt,
        int retryCount,
        String lastError,
        LocalDateTime lastAttemptAt,
        LocalDateTime nextRetryAt,
        LocalDateTime processingStartedAt
) {

    public static NotificationResponse from(NotificationResult result) {
        Objects.requireNonNull(result, "result는 필수입니다.");
        return new NotificationResponse(result.id(), result.requestId(), result.requesterId(), result.recipient(), result.channel(), result.title(), result.content(), result.status(), result.requestedAt(), result.sentAt(), result.retryCount(), result.lastError(), result.lastAttemptAt(), result.nextRetryAt(), result.processingStartedAt());
    }
}
