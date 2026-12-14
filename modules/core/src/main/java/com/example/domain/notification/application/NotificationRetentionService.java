package com.example.domain.notification.application;

import com.example.domain.notification.application.port.out.NotificationOutboxRepository;
import com.example.domain.notification.application.port.out.NotificationRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class NotificationRetentionService {

    private final NotificationRepository notificationRepository;
    private final NotificationOutboxRepository outboxRepository;
    private final Clock clock;

    @Transactional
    public RetentionResult purge(Duration retentionPeriod, int batchSize) {
        validate(retentionPeriod, batchSize);
        LocalDateTime cutoff = LocalDateTime.now(clock).minus(retentionPeriod);
        List<String> requestIds = notificationRepository.findPurgeableRequestIds(cutoff, batchSize);
        if (requestIds.isEmpty()) {
            return new RetentionResult(0, 0);
        }

        int deletedOutboxCount = outboxRepository.deleteByRequestIds(requestIds);
        int deletedNotificationCount = notificationRepository.deletePurgeableByRequestIds(requestIds, cutoff);
        if (deletedNotificationCount != requestIds.size()) {
            throw new IllegalStateException("보관 기간이 지난 알림 삭제 건수가 조회 건수와 일치하지 않습니다.");
        }
        return new RetentionResult(deletedNotificationCount, deletedOutboxCount);
    }

    @Transactional(readOnly = true)
    public RetentionBacklog inspect(Duration retentionPeriod) {
        validateRetentionPeriod(retentionPeriod);
        LocalDateTime now = LocalDateTime.now(clock);
        LocalDateTime cutoff = now.minus(retentionPeriod);
        long remainingNotificationCount = notificationRepository.countPurgeable(cutoff);
        if (remainingNotificationCount == 0) {
            return RetentionBacklog.empty();
        }

        LocalDateTime oldestRequestedAt = notificationRepository.findOldestPurgeableRequestedAt(cutoff)
                .orElseThrow(() -> new IllegalStateException("정리 대상 알림 수와 가장 오래된 요청 시각이 일치하지 않습니다."));
        Duration oldestOverdue = Duration.between(oldestRequestedAt.plus(retentionPeriod), now);
        return new RetentionBacklog(remainingNotificationCount, oldestRequestedAt, oldestOverdue);
    }

    private void validate(Duration retentionPeriod, int batchSize) {
        validateRetentionPeriod(retentionPeriod);
        if (batchSize <= 0) {
            throw new IllegalArgumentException("batchSize는 0보다 커야 합니다.");
        }
    }

    private void validateRetentionPeriod(Duration retentionPeriod) {
        if (retentionPeriod == null || retentionPeriod.isZero() || retentionPeriod.isNegative()) {
            throw new IllegalArgumentException("retentionPeriod는 0보다 커야 합니다.");
        }
    }

    public record RetentionResult(int deletedNotificationCount, int deletedOutboxCount) {
    }

    public record RetentionBacklog(
            long remainingNotificationCount,
            LocalDateTime oldestRequestedAt,
            Duration oldestOverdue
    ) {
        public static RetentionBacklog empty() {
            return new RetentionBacklog(0, null, Duration.ZERO);
        }
    }
}
