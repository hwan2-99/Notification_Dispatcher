package com.example.domain.notification.service;

import com.example.global.aop.Idempotent;
import com.example.global.exception.BusinessException;
import com.example.global.exception.ErrorCode;
import com.example.domain.notification.dto.event.NotificationEvent;
import com.example.domain.notification.dto.request.NotificationRequest;
import com.example.domain.notification.dto.response.NotificationResponse;
import com.example.domain.notification.entity.Notification;
import com.example.domain.notification.repository.NotificationRepository;
import java.time.LocalDateTime;
import java.util.concurrent.TimeUnit;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Slf4j
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class NotificationService {

    private final NotificationRepository notificationRepository;
    private final ApplicationEventPublisher eventPublisher;

    @Idempotent(prefix = "notification:register:", key = "#request.requestId()", expiration = 5, timeUnit = TimeUnit.MINUTES)
    @Transactional
    public NotificationResponse register(NotificationRequest request) {
        validateDuplicateRequest(request.requestId());
        Notification notification = Notification.create(request.requestId(), request.recipient(), request.channel(), request.title(), request.content(), LocalDateTime.now());

        try {
            Notification savedNotification = notificationRepository.save(notification);
            eventPublisher.publishEvent(NotificationEvent.from(savedNotification));
            return NotificationResponse.from(savedNotification);
        } catch (DataIntegrityViolationException exception) {
            throw new BusinessException(ErrorCode.DUPLICATE_NOTIFICATION);
        }
    }

    @Transactional
    public void send(NotificationEvent event) {
        Notification notification = notificationRepository.findByRequestId(event.requestId())
                .orElseThrow(() -> new BusinessException(ErrorCode.NOTIFICATION_NOT_FOUND));

        if (notification.isSent()) {
            return;
        }

        log.info("[MOCK NOTIFICATION SENT] requestId={}, recipient={}, channel={}, content={}", event.requestId(), event.recipient(), event.channel(), event.content());
        notification.markAsSent(LocalDateTime.now());
    }

    private void validateDuplicateRequest(String requestId) {
        if (notificationRepository.existsByRequestId(requestId)) {
            throw new BusinessException(ErrorCode.DUPLICATE_NOTIFICATION);
        }
    }
}
