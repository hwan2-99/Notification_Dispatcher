package com.example.infra.notification;

import com.example.domain.notification.application.NotificationRetryDispatchService;
import com.example.infra.config.NotificationRetryDispatchProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@ConditionalOnProperty(prefix = "notification.worker", name = "enabled", havingValue = "true", matchIfMissing = true)
@RequiredArgsConstructor
public class NotificationRetryDispatchScheduler {

    private final NotificationRetryDispatchService retryDispatchService;
    private final NotificationRetryDispatchProperties properties;

    @Scheduled(fixedDelayString = "${notification.retry-dispatch.fixed-delay:1s}", initialDelayString = "${notification.retry-dispatch.initial-delay:1s}")
    public void dispatch() {
        int dispatchedCount = retryDispatchService.dispatch(properties.batchSize());
        if (dispatchedCount > 0) {
            log.info("Retry-After 만기 알림 재발행 완료. dispatchedCount={}", dispatchedCount);
        }
    }
}
