package com.example.infra.persistence.outbox;

import com.example.domain.notification.outbox.NotificationOutboxStatus;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface NotificationOutboxJpaRepository extends JpaRepository<NotificationOutboxEntity, Long> {

    @Transactional
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            delete from NotificationOutboxEntity outbox
            where outbox.event.requestId in :requestIds
            """)
    int deleteByRequestIds(@Param("requestIds") List<String> requestIds);

    @Transactional
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update NotificationOutboxEntity outbox
            set outbox.dispatch.state.status = :pendingStatus,
                outbox.dispatch.state.attemptCount = 0,
                outbox.dispatch.state.lastError = null,
                outbox.dispatch.schedule.nextAttemptAt = :nextAttemptAt,
                outbox.dispatch.schedule.publishedAt = null,
                outbox.dispatch.schedule.processingStartedAt = null
            where outbox.event.requestId = :requestId
            """)
    int requeue(
            @Param("requestId") String requestId,
            @Param("pendingStatus") NotificationOutboxStatus pendingStatus,
            @Param("nextAttemptAt") LocalDateTime nextAttemptAt
    );

    @Query("""
            select outbox.id
            from NotificationOutboxEntity outbox
            where (
                    outbox.dispatch.state.status in :readyStatuses
                    and outbox.dispatch.schedule.nextAttemptAt <= :currentTime
                  )
               or (
                    outbox.dispatch.state.status = :processingStatus
                    and outbox.dispatch.schedule.processingStartedAt <= :processingCutoff
                  )
            order by outbox.dispatch.schedule.nextAttemptAt asc, outbox.id asc
            """)
    List<Long> findDispatchableIds(
            @Param("readyStatuses") List<NotificationOutboxStatus> readyStatuses,
            @Param("processingStatus") NotificationOutboxStatus processingStatus,
            @Param("currentTime") LocalDateTime currentTime,
            @Param("processingCutoff") LocalDateTime processingCutoff,
            Pageable pageable
    );

    @Transactional
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update NotificationOutboxEntity outbox
            set outbox.dispatch.state.status = :processingStatus,
                outbox.dispatch.schedule.processingStartedAt = :processingStartedAt
            where outbox.id = :id
              and (
                    (
                        outbox.dispatch.state.status in :readyStatuses
                        and outbox.dispatch.schedule.nextAttemptAt <= :processingStartedAt
                    )
                    or (
                        outbox.dispatch.state.status = :processingStatus
                        and outbox.dispatch.schedule.processingStartedAt <= :processingCutoff
                    )
                  )
            """)
    int claim(
            @Param("id") Long id,
            @Param("readyStatuses") List<NotificationOutboxStatus> readyStatuses,
            @Param("processingStatus") NotificationOutboxStatus processingStatus,
            @Param("processingStartedAt") LocalDateTime processingStartedAt,
            @Param("processingCutoff") LocalDateTime processingCutoff
    );

    @Transactional
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update NotificationOutboxEntity outbox
            set outbox.dispatch.state.status = :processingStatus,
                outbox.dispatch.schedule.processingStartedAt = :processingStartedAt
            where outbox.id in :ids
              and (
                    (
                        outbox.dispatch.state.status in :readyStatuses
                        and outbox.dispatch.schedule.nextAttemptAt <= :processingStartedAt
                    )
                    or (
                        outbox.dispatch.state.status = :processingStatus
                        and outbox.dispatch.schedule.processingStartedAt <= :processingCutoff
                    )
                  )
            """)
    int claimAll(
            @Param("ids") List<Long> ids,
            @Param("readyStatuses") List<NotificationOutboxStatus> readyStatuses,
            @Param("processingStatus") NotificationOutboxStatus processingStatus,
            @Param("processingStartedAt") LocalDateTime processingStartedAt,
            @Param("processingCutoff") LocalDateTime processingCutoff
    );

    @Query("""
            select outbox
            from NotificationOutboxEntity outbox
            where outbox.id in :ids
              and outbox.dispatch.state.status = :processingStatus
              and outbox.dispatch.schedule.processingStartedAt = :processingStartedAt
            order by outbox.id
            """)
    List<NotificationOutboxEntity> findClaimed(
            @Param("ids") List<Long> ids,
            @Param("processingStatus") NotificationOutboxStatus processingStatus,
            @Param("processingStartedAt") LocalDateTime processingStartedAt
    );

    @Transactional
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update NotificationOutboxEntity outbox
            set outbox.dispatch.state.status = :publishedStatus,
                outbox.dispatch.schedule.publishedAt = :publishedAt,
                outbox.dispatch.schedule.nextAttemptAt = null,
                outbox.dispatch.state.lastError = null,
                outbox.dispatch.schedule.processingStartedAt = null
            where outbox.id = :id
              and outbox.dispatch.state.status = :processingStatus
              and outbox.dispatch.schedule.processingStartedAt = :processingStartedAt
            """)
    int markPublished(
            @Param("id") Long id,
            @Param("processingStatus") NotificationOutboxStatus processingStatus,
            @Param("publishedStatus") NotificationOutboxStatus publishedStatus,
            @Param("processingStartedAt") LocalDateTime processingStartedAt,
            @Param("publishedAt") LocalDateTime publishedAt
    );

    @Transactional
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update NotificationOutboxEntity outbox
            set outbox.dispatch.state.status = :publishedStatus,
                outbox.dispatch.schedule.publishedAt = :publishedAt,
                outbox.dispatch.schedule.nextAttemptAt = null,
                outbox.dispatch.state.lastError = null,
                outbox.dispatch.schedule.processingStartedAt = null
            where outbox.id in :ids
              and outbox.dispatch.state.status = :processingStatus
              and outbox.dispatch.schedule.processingStartedAt = :processingStartedAt
            """)
    int markPublishedAll(
            @Param("ids") List<Long> ids,
            @Param("processingStatus") NotificationOutboxStatus processingStatus,
            @Param("publishedStatus") NotificationOutboxStatus publishedStatus,
            @Param("processingStartedAt") LocalDateTime processingStartedAt,
            @Param("publishedAt") LocalDateTime publishedAt
    );

    @Transactional
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update NotificationOutboxEntity outbox
            set outbox.dispatch.state.status = :retryWaitStatus,
                outbox.dispatch.state.attemptCount = outbox.dispatch.state.attemptCount + 1,
                outbox.dispatch.schedule.nextAttemptAt = :nextAttemptAt,
                outbox.dispatch.state.lastError = :errorMessage,
                outbox.dispatch.schedule.processingStartedAt = null
            where outbox.id = :id
              and outbox.dispatch.state.status = :processingStatus
              and outbox.dispatch.schedule.processingStartedAt = :processingStartedAt
              and outbox.dispatch.state.attemptCount + 1 < :maxAttempts
            """)
    int markRetryWait(
            @Param("id") Long id,
            @Param("processingStatus") NotificationOutboxStatus processingStatus,
            @Param("retryWaitStatus") NotificationOutboxStatus retryWaitStatus,
            @Param("processingStartedAt") LocalDateTime processingStartedAt,
            @Param("errorMessage") String errorMessage,
            @Param("nextAttemptAt") LocalDateTime nextAttemptAt,
            @Param("maxAttempts") int maxAttempts
    );

    @Transactional
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update NotificationOutboxEntity outbox
            set outbox.dispatch.state.status = :deadStatus,
                outbox.dispatch.state.attemptCount = outbox.dispatch.state.attemptCount + 1,
                outbox.dispatch.schedule.nextAttemptAt = null,
                outbox.dispatch.state.lastError = :errorMessage,
                outbox.dispatch.schedule.processingStartedAt = null
            where outbox.id = :id
              and outbox.dispatch.state.status = :processingStatus
              and outbox.dispatch.schedule.processingStartedAt = :processingStartedAt
              and outbox.dispatch.state.attemptCount + 1 >= :maxAttempts
            """)
    int markDead(
            @Param("id") Long id,
            @Param("processingStatus") NotificationOutboxStatus processingStatus,
            @Param("deadStatus") NotificationOutboxStatus deadStatus,
            @Param("processingStartedAt") LocalDateTime processingStartedAt,
            @Param("errorMessage") String errorMessage,
            @Param("maxAttempts") int maxAttempts
    );
}
