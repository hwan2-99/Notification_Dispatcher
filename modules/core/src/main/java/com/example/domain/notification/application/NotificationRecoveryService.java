package com.example.domain.notification.application;

import com.example.domain.notification.application.port.out.NotificationEventPublisher;
import com.example.domain.notification.application.port.out.NotificationRepository;
import com.example.domain.notification.event.NotificationEvent;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class NotificationRecoveryService {

    private static final String PROCESSING_TIMEOUT_ERROR = "발송 처리 제한시간을 초과했습니다.";

    private final NotificationRepository notificationRepository;
    private final NotificationEventPublisher eventPublisher;

    @Transactional
    public RecoveryResult recover(Duration processingTimeout, int batchSize) {
        validate(processingTimeout, batchSize);
        LocalDateTime recoveredAt = LocalDateTime.now();
        LocalDateTime cutoff = recoveredAt.minus(processingTimeout);
        int recoveredCount = notificationRepository.recoverStaleProcessing(cutoff, recoveredAt, PROCESSING_TIMEOUT_ERROR);
        List<String> requestIds = notificationRepository.findRecoverableRequestIds(recoveredAt, cutoff, batchSize);
        requestIds.forEach(requestId -> eventPublisher.publish(new NotificationEvent(requestId)));
        return new RecoveryResult(recoveredCount, requestIds.size());
    }

    private void validate(Duration processingTimeout, int batchSize) {
        if (processingTimeout == null || processingTimeout.isZero() || processingTimeout.isNegative()) {
            throw new IllegalArgumentException("processingTimeout은 0보다 커야 합니다.");
        }
        if (batchSize <= 0) {
            throw new IllegalArgumentException("batchSize는 0보다 커야 합니다.");
        }
    }

    public record RecoveryResult(int recoveredCount, int publishedCount) {
    }
}
