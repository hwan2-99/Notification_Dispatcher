package com.example.infra.notification;

import com.example.domain.notification.application.NotificationRetentionService;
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
        if (deletedNotificationCount > 0) {
            log.info(
                    "보관 기간이 지난 알림 정리 완료. deletedNotificationCount={}, deletedOutboxCount={}",
                    deletedNotificationCount,
                    deletedOutboxCount
            );
        }
    }
}
