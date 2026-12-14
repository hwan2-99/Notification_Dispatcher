package com.example.domain.notification.application.port.out;

import com.example.domain.notification.outbox.NotificationOutbox;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface NotificationOutboxRepository {

    NotificationOutbox save(NotificationOutbox outbox);

    boolean requeue(String requestId, LocalDateTime nextAttemptAt);

    Optional<NotificationOutbox> findById(Long id);

    List<Long> findDispatchableIds(LocalDateTime currentTime, LocalDateTime processingCutoff, int limit);

    boolean claim(Long id, LocalDateTime processingStartedAt, LocalDateTime processingCutoff);

    int claimAll(List<Long> ids, LocalDateTime processingStartedAt, LocalDateTime processingCutoff);

    List<NotificationOutbox> findClaimed(List<Long> ids, LocalDateTime processingStartedAt);

    boolean markPublished(Long id, LocalDateTime processingStartedAt, LocalDateTime publishedAt);

    int markPublishedAll(List<Long> ids, LocalDateTime processingStartedAt, LocalDateTime publishedAt);

    boolean markRetryWait(Long id, LocalDateTime processingStartedAt, String errorMessage, LocalDateTime nextAttemptAt, int maxAttempts);

    boolean markDead(Long id, LocalDateTime processingStartedAt, String errorMessage, int maxAttempts);

    int deleteByRequestIds(List<String> requestIds);
}
