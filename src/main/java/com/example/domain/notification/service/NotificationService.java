package com.example.domain.notification.service;

import com.example.common.exception.ErrorCode;
import com.example.common.exception.NotificationException;
import com.example.domain.notification.dto.event.NotificationEvent;
import com.example.domain.notification.dto.request.NotificationRequest;
import com.example.domain.notification.dto.response.NotificationResponse;
import com.example.domain.notification.entity.Notification;
import com.example.domain.notification.repository.NotificationRepository;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class NotificationService {

    private final NotificationRepository notificationRepository;
    private final NotificationProducer notificationProducer;

    @Transactional
    public NotificationResponse register(NotificationRequest request) {
        validateDuplicateRequest(request.requestId());
        Notification notification = Notification.create(request.requestId(), request.recipient(), request.channel(), request.title(), request.content(), LocalDateTime.now());

        try {
            Notification savedNotification = notificationRepository.save(notification);
            notificationProducer.send(NotificationEvent.from(savedNotification));
            return NotificationResponse.from(savedNotification);
        } catch (DataIntegrityViolationException exception) {
            throw new NotificationException(ErrorCode.DUPLICATE_NOTIFICATION);
        }
    }

    private void validateDuplicateRequest(String requestId) {
        if (notificationRepository.existsByRequestId(requestId)) {
            throw new NotificationException(ErrorCode.DUPLICATE_NOTIFICATION);
        }
    }
}
