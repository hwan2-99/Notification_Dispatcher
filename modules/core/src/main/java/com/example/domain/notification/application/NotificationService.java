package com.example.domain.notification.application;

import com.example.domain.notification.application.port.in.GetNotificationUseCase;
import com.example.domain.notification.application.port.in.RegisterNotificationUseCase;
import com.example.domain.notification.application.port.in.SendNotificationUseCase;
import com.example.domain.notification.application.port.out.NotificationRepository;
import com.example.domain.notification.application.port.out.NotificationSender;
import com.example.domain.notification.entity.Notification;
import com.example.domain.notification.event.NotificationEvent;
import com.example.global.aop.Idempotent;
import com.example.global.exception.BusinessException;
import com.example.global.exception.ErrorCode;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.concurrent.TimeUnit;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class NotificationService implements RegisterNotificationUseCase, GetNotificationUseCase, SendNotificationUseCase {

    private final NotificationRepository notificationRepository;
    private final NotificationOutboxService notificationOutboxService;
    private final NotificationSender notificationSender;
    private final NotificationClaimService notificationClaimService;
    private final NotificationResultService notificationResultService;
    private final Clock clock;

    @Override
    @Idempotent(prefix = "notification:register:", key = "#command.requestId()", expiration = 5, timeUnit = TimeUnit.MINUTES)
    @Transactional
    public NotificationResult register(RegisterNotificationCommand command) {
        Notification existingNotification = notificationRepository.findByRequestId(command.requestId()).orElse(null);
        if (existingNotification != null) {
            validateSameRequest(existingNotification, command);
            return NotificationResult.from(existingNotification);
        }

        Notification notification = Notification.create(command.requestId(), command.requesterId(), command.recipient(), command.channel(), command.title(), command.content(), LocalDateTime.now(clock));
        Notification savedNotification = notificationRepository.save(notification);
        notificationOutboxService.append(savedNotification.getRequestId());
        return NotificationResult.from(savedNotification);
    }

    @Override
    @Transactional(readOnly = true)
    public NotificationResult getByRequestId(String requestId) {
        Notification notification = notificationRepository.findByRequestId(requestId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOTIFICATION_NOT_FOUND));
        return NotificationResult.from(notification);
    }

    @Override
    public void send(NotificationEvent event) {
        notificationClaimService.claim(event.requestId()).ifPresent(claimed -> {
            var sendResult = notificationSender.send(claimed.notification());
            boolean completed = notificationResultService.complete(event.requestId(), claimed.processingAttemptId(), sendResult);
            if (!completed) {
                return;
            }
            if (sendResult.isRetryable() && sendResult.retryAfter() == null) {
                throw new NotificationRetryableException(event.requestId(), sendResult.errorMessage());
            }
        });
    }

    private void validateSameRequest(Notification existingNotification, RegisterNotificationCommand command) {
        if (!existingNotification.hasSameRequest(command.requesterId(), command.recipient(), command.channel(), command.title(), command.content())) {
            throw new BusinessException(ErrorCode.IDEMPOTENCY_KEY_CONFLICT);
        }
    }
}
