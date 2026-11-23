package com.example.domain.notification.application;

import com.example.domain.notification.application.port.out.NotificationRepository;
import com.example.domain.notification.entity.Notification;
import com.example.global.exception.BusinessException;
import com.example.global.exception.ErrorCode;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class NotificationClaimService {

    private final NotificationRepository notificationRepository;

    @Transactional
    public Optional<ClaimedNotification> claim(String requestId) {
        LocalDateTime processingStartedAt = LocalDateTime.now();
        String processingAttemptId = UUID.randomUUID().toString();
        if (notificationRepository.claimForSending(requestId, processingAttemptId, processingStartedAt)) {
            Notification notification = notificationRepository.findByRequestId(requestId)
                    .orElseThrow(() -> new BusinessException(ErrorCode.NOTIFICATION_NOT_FOUND));
            return Optional.of(new ClaimedNotification(notification, processingAttemptId));
        }

        if (notificationRepository.findByRequestId(requestId).isEmpty()) {
            throw new BusinessException(ErrorCode.NOTIFICATION_NOT_FOUND);
        }
        return Optional.empty();
    }
}
