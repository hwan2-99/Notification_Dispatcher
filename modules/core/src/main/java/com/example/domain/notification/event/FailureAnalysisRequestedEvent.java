package com.example.domain.notification.event;

import com.example.domain.notification.application.port.out.NotificationSendResult;
import com.example.domain.notification.entity.Notification;
import com.example.domain.notification.entity.NotificationChannel;
import com.example.domain.notification.entity.NotificationStatus;

public record FailureAnalysisRequestedEvent(
        String analysisId,
        String requestId,
        NotificationStatus notificationStatus,
        NotificationChannel channel,
        String errorMessage,
        Integer externalStatusCode,
        int retryCount,
        String occurredAt
) {

    public static FailureAnalysisRequestedEvent from(
            Notification notification,
            String processingAttemptId,
            NotificationSendResult sendResult
    ) {
        return new FailureAnalysisRequestedEvent(
                processingAttemptId,
                notification.getRequestId(),
                notification.getStatus(),
                notification.getChannel(),
                sendResult.errorMessage(),
                sendResult.externalStatusCode(),
                notification.getNotificationRetry().getRetryCount(),
                notification.getNotificationRetry().getLastAttemptAt().toString()
        );
    }
}
