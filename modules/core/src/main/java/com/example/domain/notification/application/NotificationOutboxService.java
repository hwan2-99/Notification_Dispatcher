package com.example.domain.notification.application;

import com.example.domain.notification.application.port.out.NotificationOutboxRepository;
import com.example.domain.notification.outbox.NotificationOutbox;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class NotificationOutboxService {

    private static final int MAX_ERROR_LENGTH = 1_000;

    private final NotificationOutboxRepository outboxRepository;

    @Transactional
    public void append(String requestId) {
        outboxRepository.save(NotificationOutbox.pending(requestId, LocalDateTime.now()));
    }

    @Transactional
    public void requeue(String requestId) {
        if (!outboxRepository.requeue(requestId, LocalDateTime.now())) {
            throw new IllegalStateException("재발행할 Outbox를 찾을 수 없습니다. requestId=" + requestId);
        }
    }

    @Transactional
    public List<NotificationOutbox> claimDispatchable(Duration processingTimeout, int batchSize) {
        validate(processingTimeout, batchSize);
        LocalDateTime processingStartedAt = LocalDateTime.now();
        LocalDateTime processingCutoff = processingStartedAt.minus(processingTimeout);
        List<Long> ids = outboxRepository.findDispatchableIds(processingStartedAt, processingCutoff, batchSize);
        if (ids.isEmpty()) {
            return List.of();
        }
        outboxRepository.claimAll(ids, processingStartedAt, processingCutoff);
        return List.copyOf(outboxRepository.findClaimed(ids, processingStartedAt));
    }

    @Transactional
    public boolean markPublished(NotificationOutbox outbox) {
        return outboxRepository.markPublished(outbox.id(), outbox.dispatch().schedule().processingStartedAt(), LocalDateTime.now());
    }

    @Transactional
    public int markPublished(List<NotificationOutbox> outboxes) {
        if (outboxes.isEmpty()) {
            return 0;
        }
        LocalDateTime processingStartedAt = outboxes.getFirst().dispatch().schedule().processingStartedAt();
        boolean containsDifferentClaim = outboxes.stream()
                .anyMatch(outbox -> !processingStartedAt.equals(outbox.dispatch().schedule().processingStartedAt()));
        if (containsDifferentClaim) {
            throw new IllegalArgumentException("같은 시각에 선점한 Outbox만 한 번에 완료할 수 있습니다.");
        }
        List<Long> ids = outboxes.stream().map(NotificationOutbox::id).toList();
        return outboxRepository.markPublishedAll(ids, processingStartedAt, LocalDateTime.now());
    }

    @Transactional
    public boolean markFailed(NotificationOutbox outbox, String errorMessage, Duration retryDelay, int maxAttempts) {
        if (retryDelay == null || retryDelay.isZero() || retryDelay.isNegative()) {
            throw new IllegalArgumentException("retryDelay는 0보다 커야 합니다.");
        }
        if (maxAttempts < 1) {
            throw new IllegalArgumentException("maxAttempts는 1 이상이어야 합니다.");
        }
        String normalizedError = normalizeError(errorMessage);
        if (outbox.dispatch().state().attemptCount() + 1 >= maxAttempts) {
            return outboxRepository.markDead(outbox.id(), outbox.dispatch().schedule().processingStartedAt(), normalizedError, maxAttempts);
        }
        return outboxRepository.markRetryWait(outbox.id(), outbox.dispatch().schedule().processingStartedAt(), normalizedError, LocalDateTime.now().plus(retryDelay), maxAttempts);
    }

    private void validate(Duration processingTimeout, int batchSize) {
        if (processingTimeout == null || processingTimeout.isZero() || processingTimeout.isNegative()) {
            throw new IllegalArgumentException("processingTimeout은 0보다 커야 합니다.");
        }
        if (batchSize <= 0) {
            throw new IllegalArgumentException("batchSize는 0보다 커야 합니다.");
        }
    }

    private String normalizeError(String errorMessage) {
        String normalized = errorMessage == null || errorMessage.isBlank() ? "Kafka 발행 실패" : errorMessage;
        return normalized.length() > MAX_ERROR_LENGTH ? normalized.substring(0, MAX_ERROR_LENGTH) : normalized;
    }
}
