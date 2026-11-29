package com.example.infra.notification;

import com.example.domain.notification.application.NotificationRecoveryService;
import com.example.domain.notification.application.NotificationRecoveryService.RecoveryResult;
import com.example.infra.config.NotificationRecoveryProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@ConditionalOnProperty(prefix = "notification.worker", name = "enabled", havingValue = "true", matchIfMissing = true)
@RequiredArgsConstructor
public class NotificationRecoveryScheduler {

    private final NotificationRecoveryService notificationRecoveryService;
    private final NotificationRecoveryProperties properties;

    @Scheduled(fixedDelayString = "${notification.recovery.fixed-delay:5m}", initialDelayString = "${notification.recovery.initial-delay:1m}")
    public void recover() {
        RecoveryResult result = notificationRecoveryService.recover(properties.processingTimeout(), properties.batchSize());
        if (result.recoveredCount() > 0 || result.publishedCount() > 0) {
            log.info("알림 복구 스케줄 완료. recoveredCount={}, publishedCount={}", result.recoveredCount(), result.publishedCount());
        }
    }
}
