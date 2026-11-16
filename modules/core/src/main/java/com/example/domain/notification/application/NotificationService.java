package com.example.domain.notification.application;

import com.example.domain.notification.application.port.in.GetNotificationUseCase;
import com.example.domain.notification.application.port.in.RegisterNotificationUseCase;
import com.example.domain.notification.application.port.in.SendNotificationUseCase;
import com.example.domain.notification.application.port.out.NotificationEventPublisher;
import com.example.domain.notification.application.port.out.NotificationRepository;
import com.example.domain.notification.application.port.out.NotificationSendResult;
import com.example.domain.notification.application.port.out.NotificationSender;
import com.example.domain.notification.entity.Notification;
import com.example.domain.notification.event.NotificationEvent;
import com.example.global.aop.Idempotent;
import com.example.global.exception.BusinessException;
import com.example.global.exception.ErrorCode;
import java.time.LocalDateTime;
import java.util.concurrent.TimeUnit;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class NotificationService implements RegisterNotificationUseCase, GetNotificationUseCase, SendNotificationUseCase {

    private final NotificationRepository notificationRepository;
    private final NotificationEventPublisher eventPublisher;
    private final NotificationSender notificationSender;
    private final NotificationRetryPolicy retryPolicy;

    @Override
    @Idempotent(prefix = "notification:register:", key = "#command.requestId()", expiration = 5, timeUnit = TimeUnit.MINUTES)
    @Transactional
    public NotificationResult register(RegisterNotificationCommand command) {
        Notification existingNotification = notificationRepository.findByRequestId(command.requestId()).orElse(null);
        if (existingNotification != null) {
            validateSameRequest(existingNotification, command);
            return NotificationResult.from(existingNotification);
        }

        Notification notification = Notification.create(command.requestId(), command.recipient(), command.channel(), command.title(), command.content(), LocalDateTime.now());
        Notification savedNotification = notificationRepository.save(notification);
        eventPublisher.publish(new NotificationEvent(savedNotification.getRequestId()));
        return NotificationResult.from(savedNotification);
    }

    @Override
    public NotificationResult getByRequestId(String requestId) {
        Notification notification = notificationRepository.findByRequestId(requestId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOTIFICATION_NOT_FOUND));
        return NotificationResult.from(notification);
    }

    @Override
    @Transactional
    public void send(NotificationEvent event) {
        Notification notification = notificationRepository.findByRequestId(event.requestId())
                .orElseThrow(() -> new BusinessException(ErrorCode.NOTIFICATION_NOT_FOUND));

        if (notification.isSent()) {
            return;
        }

        if (!notificationRepository.claimForSending(event.requestId())) {
            return;
        }

        Notification claimedNotification = notificationRepository.findByRequestId(event.requestId())
                .orElseThrow(() -> new BusinessException(ErrorCode.NOTIFICATION_NOT_FOUND));
        NotificationSendResult sendResult = notificationSender.send(claimedNotification);
        applySendResult(claimedNotification, sendResult, LocalDateTime.now());
        notificationRepository.save(claimedNotification);
    }

    private void applySendResult(Notification notification, NotificationSendResult sendResult, LocalDateTime attemptedAt) {
        if (sendResult.isSuccess()) {
            notification.markAsSent(attemptedAt);
            return;
        }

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

        notification.markAsRetryWait(sendResult.errorMessage(), attemptedAt, retryPolicy.nextRetryAt(retryCount, attemptedAt));
    }

    private void validateSameRequest(Notification existingNotification, RegisterNotificationCommand command) {
        if (!existingNotification.hasSameRequest(command.recipient(), command.channel(), command.title(), command.content())) {
            throw new BusinessException(ErrorCode.IDEMPOTENCY_KEY_CONFLICT);
        }
    }
}
