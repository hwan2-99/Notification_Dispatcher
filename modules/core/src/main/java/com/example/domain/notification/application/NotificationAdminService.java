package com.example.domain.notification.application;

import com.example.domain.notification.application.port.in.GetDeadNotificationsUseCase;
import com.example.domain.notification.application.port.in.RetryDeadNotificationUseCase;
import com.example.domain.notification.application.port.out.NotificationEventPublisher;
import com.example.domain.notification.application.port.out.NotificationRepository;
import com.example.domain.notification.entity.Notification;
import com.example.domain.notification.entity.NotificationStatus;
import com.example.domain.notification.event.NotificationEvent;
import com.example.global.exception.BusinessException;
import com.example.global.exception.ErrorCode;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class NotificationAdminService implements GetDeadNotificationsUseCase, RetryDeadNotificationUseCase {

    private static final int MAX_PAGE_SIZE = 100;

    private final NotificationRepository notificationRepository;
    private final NotificationEventPublisher eventPublisher;

    @Override
    @Transactional(readOnly = true)
    public NotificationPageResult getDeadNotifications(int page, int size) {
        validatePage(page, size);
        List<NotificationResult> content = notificationRepository
                .findByStatus(NotificationStatus.DEAD, page, size)
                .stream()
                .map(NotificationResult::from)
                .toList();
        long totalElements = notificationRepository.countByStatus(NotificationStatus.DEAD);
        int totalPages = (int) ((totalElements + size - 1) / size);
        return new NotificationPageResult(content, page, size, totalElements, totalPages);
    }

    @Override
    @Transactional
    public NotificationResult retryDeadNotification(String requestId) {
        if (!notificationRepository.resetDeadForRetry(requestId)) {
            notificationRepository.findByRequestId(requestId)
                    .orElseThrow(() -> new BusinessException(ErrorCode.NOTIFICATION_NOT_FOUND));
            throw new BusinessException(ErrorCode.NOTIFICATION_NOT_RETRYABLE);
        }

        Notification notification = notificationRepository.findByRequestId(requestId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOTIFICATION_NOT_FOUND));
        eventPublisher.publish(new NotificationEvent(requestId));
        return NotificationResult.from(notification);
    }

    private void validatePage(int page, int size) {
        if (page < 0) {
            throw new IllegalArgumentException("page는 0 이상이어야 합니다.");
        }
        if (size <= 0 || size > MAX_PAGE_SIZE) {
            throw new IllegalArgumentException("size는 1 이상 100 이하여야 합니다.");
        }
    }
}
