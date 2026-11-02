package com.example.notification.service;

import com.example.common.exception.ErrorCode;
import com.example.notification.domain.Notification;
import com.example.notification.dto.request.NotificationRequest;
import com.example.notification.dto.response.NotificationResponse;
import com.example.notification.exception.NotificationException;
import com.example.notification.repository.NotificationRepository;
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

    @Transactional
    public NotificationResponse register(NotificationRequest request) {
        validateDuplicateRequest(request.requestId());
        Notification notification = Notification.create(request.requestId(), request.recipient(), request.channel(), request.title(), request.content(), LocalDateTime.now());

        try {
            return NotificationResponse.from(notificationRepository.save(notification));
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
