package com.example.infra.persistence.outbox;

import com.example.domain.notification.application.port.out.NotificationOutboxRepository;
import com.example.domain.notification.outbox.NotificationOutbox;
import com.example.domain.notification.outbox.NotificationOutboxStatus;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class NotificationOutboxRepositoryAdapter implements NotificationOutboxRepository {

    private static final List<NotificationOutboxStatus> READY_STATUSES = List.of(NotificationOutboxStatus.PENDING, NotificationOutboxStatus.RETRY_WAIT);

    private final NotificationOutboxJpaRepository outboxJpaRepository;

    @Override
    public NotificationOutbox save(NotificationOutbox outbox) {
        return outboxJpaRepository.saveAndFlush(NotificationOutboxEntity.from(outbox)).toDomain();
    }

    @Override
    public boolean requeue(String requestId, LocalDateTime nextAttemptAt) {
        return outboxJpaRepository.requeue(requestId, NotificationOutboxStatus.PENDING, nextAttemptAt) == 1;
    }

    @Override
    public Optional<NotificationOutbox> findById(Long id) {
        return outboxJpaRepository.findById(id).map(NotificationOutboxEntity::toDomain);
    }

    @Override
    public List<Long> findDispatchableIds(LocalDateTime currentTime, LocalDateTime processingCutoff, int limit) {
        return outboxJpaRepository.findDispatchableIds(READY_STATUSES, NotificationOutboxStatus.PROCESSING, currentTime, processingCutoff, PageRequest.of(0, limit));
    }

    @Override
    public boolean claim(Long id, LocalDateTime processingStartedAt, LocalDateTime processingCutoff) {
        return outboxJpaRepository.claim(id, READY_STATUSES, NotificationOutboxStatus.PROCESSING, processingStartedAt, processingCutoff) == 1;
    }

    @Override
    public int claimAll(List<Long> ids, LocalDateTime processingStartedAt, LocalDateTime processingCutoff) {
        return outboxJpaRepository.claimAll(ids, READY_STATUSES, NotificationOutboxStatus.PROCESSING, processingStartedAt, processingCutoff);
    }

    @Override
    public List<NotificationOutbox> findClaimed(List<Long> ids, LocalDateTime processingStartedAt) {
        return outboxJpaRepository.findClaimed(ids, NotificationOutboxStatus.PROCESSING, processingStartedAt).stream()
                .map(NotificationOutboxEntity::toDomain)
                .toList();
    }

    @Override
    public boolean markPublished(Long id, LocalDateTime processingStartedAt, LocalDateTime publishedAt) {
        return outboxJpaRepository.markPublished(id, NotificationOutboxStatus.PROCESSING, NotificationOutboxStatus.PUBLISHED, processingStartedAt, publishedAt) == 1;
    }

    @Override
    public int markPublishedAll(List<Long> ids, LocalDateTime processingStartedAt, LocalDateTime publishedAt) {
        return outboxJpaRepository.markPublishedAll(ids, NotificationOutboxStatus.PROCESSING, NotificationOutboxStatus.PUBLISHED, processingStartedAt, publishedAt);
    }

    @Override
    public boolean markRetryWait(Long id, LocalDateTime processingStartedAt, String errorMessage, LocalDateTime nextAttemptAt, int maxAttempts) {
        return outboxJpaRepository.markRetryWait(id, NotificationOutboxStatus.PROCESSING, NotificationOutboxStatus.RETRY_WAIT, processingStartedAt, errorMessage, nextAttemptAt, maxAttempts) == 1;
    }

    @Override
    public boolean markDead(Long id, LocalDateTime processingStartedAt, String errorMessage, int maxAttempts) {
        return outboxJpaRepository.markDead(id, NotificationOutboxStatus.PROCESSING, NotificationOutboxStatus.DEAD, processingStartedAt, errorMessage, maxAttempts) == 1;
    }

    @Override
    public int deleteByRequestIds(List<String> requestIds) {
        return outboxJpaRepository.deleteByRequestIds(requestIds);
    }
}
