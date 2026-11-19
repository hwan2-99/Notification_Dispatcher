package com.example.domain.notification.application;

import com.example.domain.notification.application.port.out.NotificationRepository;
import com.example.domain.notification.application.port.out.NotificationSendResult;
import com.example.domain.notification.entity.Notification;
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

    @Transactional
    public void complete(String requestId, NotificationSendResult sendResult) {
        if (sendResult.isSuccess()) {
            if (!notificationRepository.markAsSent(requestId, LocalDateTime.now())) {
                throw new BusinessException(ErrorCode.NOTIFICATION_NOT_FOUND);
            }
            return;
        }
        Notification notification = notificationRepository.findByRequestId(requestId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOTIFICATION_NOT_FOUND));
        applySendResult(notification, sendResult, LocalDateTime.now());
        notificationRepository.save(notification);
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
