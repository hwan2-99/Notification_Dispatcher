package com.example.infra.outbox;

import com.example.domain.notification.application.NotificationOutboxService;
import com.example.domain.notification.event.NotificationEvent;
import com.example.domain.notification.outbox.NotificationOutbox;
import com.example.infra.config.NotificationOutboxProperties;
import com.example.infra.kafka.KafkaNotificationProducer;
import java.util.List;
import java.util.concurrent.CompletionException;
import java.util.concurrent.TimeUnit;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class NotificationOutboxDispatcher {

    private final NotificationOutboxService outboxService;
    private final KafkaNotificationProducer notificationProducer;
    private final NotificationOutboxProperties properties;

    @Scheduled(fixedDelayString = "${notification.outbox.fixed-delay:1s}", initialDelayString = "${notification.outbox.initial-delay:1s}")
    public void dispatch() {
        validatePublishTimeout();
        List<NotificationOutbox> outboxes = outboxService.claimDispatchable(properties.processingTimeout(), properties.batchSize());
        outboxes.forEach(this::publish);
        if (!outboxes.isEmpty()) {
            log.info("Outbox Kafka 발행 요청 완료. claimedCount={}", outboxes.size());
        }
    }

    private void publish(NotificationOutbox outbox) {
        try {
            notificationProducer.send(new NotificationEvent(outbox.event().requestId()))
                    .orTimeout(properties.publishTimeout().toMillis(), TimeUnit.MILLISECONDS)
                    .whenComplete((result, exception) -> complete(outbox, exception));
        } catch (RuntimeException exception) {
            markFailed(outbox, exception);
        }
    }

    private void complete(NotificationOutbox outbox, Throwable exception) {
        if (exception == null) {
            if (!outboxService.markPublished(outbox)) {
                log.warn("Outbox 발행 성공 결과를 반영하지 못했습니다. outboxId={}, eventId={}", outbox.id(), outbox.event().eventId());
            }
            return;
        }
        markFailed(outbox, exception);
    }

    private void markFailed(NotificationOutbox outbox, Throwable throwable) {
        Throwable cause = unwrap(throwable);
        if (!outboxService.markFailed(outbox, cause.getMessage(), properties.retryDelay(), properties.maxAttempts())) {
            log.warn("Outbox 발행 실패 결과를 반영하지 못했습니다. outboxId={}, eventId={}", outbox.id(), outbox.event().eventId(), cause);
        }
    }

    private Throwable unwrap(Throwable throwable) {
        if ((throwable instanceof CompletionException || throwable instanceof java.util.concurrent.ExecutionException) && throwable.getCause() != null) {
            return throwable.getCause();
        }
        return throwable;
    }

    private void validatePublishTimeout() {
        if (properties.publishTimeout() == null || properties.publishTimeout().isZero() || properties.publishTimeout().isNegative()) {
            throw new IllegalArgumentException("publishTimeout은 0보다 커야 합니다.");
        }
    }
}
