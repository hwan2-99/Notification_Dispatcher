package com.example.domain.notification.application;

import com.example.domain.notification.application.port.out.FailureAnalysisEventPublisher;
import com.example.domain.notification.application.port.out.NotificationRepository;
import com.example.domain.notification.application.port.out.NotificationSendResult;
import com.example.domain.notification.entity.Notification;
import com.example.domain.notification.event.FailureAnalysisRequestedEvent;
import com.example.global.exception.BusinessException;
import com.example.global.exception.ErrorCode;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class NotificationResultService {

    private final NotificationRepository notificationRepository;
    private final NotificationRetryPolicy retryPolicy;
    private final FailureAnalysisEventPublisher failureAnalysisEventPublisher;

    @Transactional
    public boolean complete(String requestId, String processingAttemptId, NotificationSendResult sendResult) {
        if (sendResult.isSuccess()) {
            if (notificationRepository.markAsSent(requestId, processingAttemptId, LocalDateTime.now())) {
                return true;
            }
            validateNotificationExists(requestId);
            return false;
        }
        Notification notification = notificationRepository.findClaimedForUpdate(requestId, processingAttemptId).orElse(null);
        if (notification == null) {
            validateNotificationExists(requestId);
            return false;
        }
        applySendResult(notification, sendResult, LocalDateTime.now());
        notificationRepository.save(notification);
        failureAnalysisEventPublisher.publish(FailureAnalysisRequestedEvent.from(notification, processingAttemptId, sendResult));
        return true;
    }

    private void validateNotificationExists(String requestId) {
        if (!notificationRepository.existsByRequestId(requestId)) {
            throw new BusinessException(ErrorCode.NOTIFICATION_NOT_FOUND);
        }
    }

    private void applySendResult(Notification notification, NotificationSendResult sendResult, LocalDateTime attemptedAt) {
        if (sendResult.isDeliveryUnknown()) {
            notification.markAsDeliveryUnknown(sendResult.errorMessage(), attemptedAt);
            return;
        }

        if (!sendResult.isRetryable()) {
            notification.markAsFailed(sendResult.errorMessage(), attemptedAt);
            return;
        }

        int retryCount = notification.getNotificationRetry().getRetryCount();
        if (retryPolicy.isExhausted(retryCount)) {
            notification.markAsDead(sendResult.errorMessage(), attemptedAt);
            return;
        }

        boolean serverDirectedRetry = sendResult.retryAfter() != null;
        notification.markAsRetryWait(sendResult.errorMessage(), attemptedAt, retryPolicy.nextRetryAt(retryCount, attemptedAt, sendResult.retryAfter()), serverDirectedRetry);
    }
}
