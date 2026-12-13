package com.example.infra.notification;

import com.example.domain.notification.application.NotificationRetentionService;
import com.example.domain.notification.application.NotificationRetentionService.RetentionBacklog;
import com.example.domain.notification.application.NotificationRetentionService.RetentionResult;
import com.example.infra.config.NotificationRetentionProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@ConditionalOnProperty(prefix = "notification.retention", name = "enabled", havingValue = "true")
@RequiredArgsConstructor
public class NotificationRetentionScheduler {

    private final NotificationRetentionService notificationRetentionService;
    private final NotificationRetentionProperties properties;

    @Scheduled(
            fixedDelayString = "${notification.retention.fixed-delay:1d}",
            initialDelayString = "${notification.retention.initial-delay:1m}"
    )
    public void purge() {
        long startedAt = System.nanoTime();
        int deletedNotificationCount = 0;
        int deletedOutboxCount = 0;
        for (int batch = 0; batch < properties.maxBatchesPerRun(); batch++) {
            RetentionResult result = notificationRetentionService.purge(properties.retentionPeriod(), properties.batchSize());
            deletedNotificationCount += result.deletedNotificationCount();
            deletedOutboxCount += result.deletedOutboxCount();
            if (result.deletedNotificationCount() < properties.batchSize()) {
                break;
            }
        }

        RetentionBacklog backlog = notificationRetentionService.inspect(properties.retentionPeriod());
        long elapsedNanos = System.nanoTime() - startedAt;
        long elapsedMillis = elapsedNanos / 1_000_000;
        double deletedPerSecond = elapsedNanos == 0
                ? 0.0
                : deletedNotificationCount / (elapsedNanos / 1_000_000_000.0);
        long maxDeletionPerRun = (long) properties.batchSize() * properties.maxBatchesPerRun();
        boolean capacityExhausted = deletedNotificationCount == maxDeletionPerRun
                && backlog.remainingNotificationCount() > 0;

        if (capacityExhausted) {
            log.warn(
                    "알림 정리 처리 한도 도달. deletedNotificationCount={}, deletedOutboxCount={}, "
                            + "deletedPerSecond={}, elapsedMillis={}, remainingNotificationCount={}, "
                            + "oldestRequestedAt={}, oldestOverdueSeconds={}, capacityExhausted=true",
                    deletedNotificationCount,
                    deletedOutboxCount,
                    deletedPerSecond,
                    elapsedMillis,
                    backlog.remainingNotificationCount(),
                    backlog.oldestRequestedAt(),
                    backlog.oldestOverdue().toSeconds()
            );
        } else {
            log.info(
                    "알림 정리 완료. deletedNotificationCount={}, deletedOutboxCount={}, "
                            + "deletedPerSecond={}, elapsedMillis={}, remainingNotificationCount={}, "
                            + "oldestRequestedAt={}, oldestOverdueSeconds={}, capacityExhausted=false",
                    deletedNotificationCount,
                    deletedOutboxCount,
                    deletedPerSecond,
                    elapsedMillis,
                    backlog.remainingNotificationCount(),
                    backlog.oldestRequestedAt(),
                    backlog.oldestOverdue().toSeconds()
            );
        }
    }
}
