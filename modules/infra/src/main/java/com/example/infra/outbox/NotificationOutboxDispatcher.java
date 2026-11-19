package com.example.infra.outbox;

import com.example.domain.notification.application.NotificationOutboxService;
import com.example.domain.notification.event.NotificationEvent;
import com.example.domain.notification.outbox.NotificationOutbox;
import com.example.infra.config.NotificationOutboxProperties;
import com.example.infra.kafka.KafkaNotificationProducer;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.TimeUnit;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@ConditionalOnProperty(prefix = "notification.worker", name = "enabled", havingValue = "true", matchIfMissing = true)
@RequiredArgsConstructor
public class NotificationOutboxDispatcher {

    private final NotificationOutboxService outboxService;
    private final KafkaNotificationProducer notificationProducer;
    private final NotificationOutboxProperties properties;

    @Scheduled(fixedDelayString = "${notification.outbox.fixed-delay:1s}", initialDelayString = "${notification.outbox.initial-delay:1s}")
    public void dispatch() {
        validatePublishTimeout();
        List<NotificationOutbox> outboxes = outboxService.claimDispatchable(properties.processingTimeout(), properties.batchSize());
        if (outboxes.isEmpty()) {
            return;
        }
        List<PublishResult> results = publish(outboxes);
        List<NotificationOutbox> published = results.stream()
                .filter(PublishResult::succeeded)
                .map(PublishResult::outbox)
                .toList();
        int completedCount = outboxService.markPublished(published);
        if (completedCount != published.size()) {
            log.warn("Outbox 발행 성공 결과 일부를 반영하지 못했습니다. publishedCount={}, completedCount={}", published.size(), completedCount);
        }
        results.stream()
                .filter(result -> !result.succeeded())
                .forEach(result -> markFailed(result.outbox(), result.exception()));
        log.debug("Outbox Kafka 발행 완료. claimedCount={}, publishedCount={}", outboxes.size(), completedCount);
    }

    private List<PublishResult> publish(List<NotificationOutbox> outboxes) {
        List<CompletableFuture<PublishResult>> futures = outboxes.stream()
                .map(this::publish)
                .toList();
        CompletableFuture.allOf(futures.toArray(CompletableFuture[]::new)).join();
        return futures.stream().map(CompletableFuture::join).toList();
    }

    private CompletableFuture<PublishResult> publish(NotificationOutbox outbox) {
        try {
            return notificationProducer.send(new NotificationEvent(outbox.event().requestId()))
                    .orTimeout(properties.publishTimeout().toMillis(), TimeUnit.MILLISECONDS)
                    .handle((result, exception) -> new PublishResult(outbox, exception));
        } catch (RuntimeException exception) {
            return CompletableFuture.completedFuture(new PublishResult(outbox, exception));
        }
    }

    private record PublishResult(NotificationOutbox outbox, Throwable exception) {

        private boolean succeeded() {
            return exception == null;
        }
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
