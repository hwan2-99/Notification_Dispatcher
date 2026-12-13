package com.example.infra.persistence.notification;

import com.example.domain.notification.entity.NotificationStatus;
import jakarta.persistence.LockModeType;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface NotificationRepository extends JpaRepository<NotificationEntity, Long> {

    Optional<NotificationEntity> findByRequestId(String requestId);

    boolean existsByRequestId(String requestId);

    @Transactional
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update NotificationEntity notification
            set notification.status = :processingStatus,
                notification.notificationRetry.processingStartedAt = :processingStartedAt,
                notification.notificationRetry.processingAttemptId = :processingAttemptId
            where notification.requestId = :requestId
              and (
                    notification.status = :pendingStatus
                    or (
                        notification.status = :retryWaitStatus
                        and notification.notificationRetry.nextRetryAt <= :processingStartedAt
                    )
                  )
            """)
    int claimForSending(
            @Param("requestId") String requestId,
            @Param("pendingStatus") NotificationStatus pendingStatus,
            @Param("retryWaitStatus") NotificationStatus retryWaitStatus,
            @Param("processingStatus") NotificationStatus processingStatus,
            @Param("processingAttemptId") String processingAttemptId,
            @Param("processingStartedAt") LocalDateTime processingStartedAt
    );

    @Transactional
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update NotificationEntity notification
            set notification.status = :sentStatus,
                notification.notificationDate.sentAt = :sentAt,
                notification.notificationRetry.nextRetryAt = null,
                notification.notificationRetry.processingStartedAt = null,
                notification.notificationRetry.processingAttemptId = null,
                notification.notificationRetry.serverDirectedRetry = false
            where notification.requestId = :requestId
              and notification.status = :processingStatus
              and notification.notificationRetry.processingAttemptId = :processingAttemptId
            """)
    int markAsSent(
            @Param("requestId") String requestId,
            @Param("processingStatus") NotificationStatus processingStatus,
            @Param("sentStatus") NotificationStatus sentStatus,
            @Param("processingAttemptId") String processingAttemptId,
            @Param("sentAt") LocalDateTime sentAt
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select notification
            from NotificationEntity notification
            where notification.requestId = :requestId
              and notification.status = :processingStatus
              and notification.notificationRetry.processingAttemptId = :processingAttemptId
            """)
    Optional<NotificationEntity> findClaimedForUpdate(
            @Param("requestId") String requestId,
            @Param("processingStatus") NotificationStatus processingStatus,
            @Param("processingAttemptId") String processingAttemptId
    );

    @Transactional
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update NotificationEntity notification
            set notification.status = :retryWaitStatus,
                notification.notificationRetry.lastError = :errorMessage,
                notification.notificationRetry.lastAttemptAt = :recoveredAt,
                notification.notificationRetry.nextRetryAt = :recoveredAt,
                notification.notificationRetry.processingStartedAt = null,
                notification.notificationRetry.processingAttemptId = null,
                notification.notificationRetry.serverDirectedRetry = false
            where notification.status = :processingStatus
              and notification.notificationRetry.processingStartedAt <= :cutoff
            """)
    int recoverStaleProcessing(
            @Param("processingStatus") NotificationStatus processingStatus,
            @Param("retryWaitStatus") NotificationStatus retryWaitStatus,
            @Param("cutoff") LocalDateTime cutoff,
            @Param("recoveredAt") LocalDateTime recoveredAt,
            @Param("errorMessage") String errorMessage
    );

    @Query("""
            select notification.requestId
            from NotificationEntity notification
            where notification.status = :retryWaitStatus
              and notification.notificationRetry.serverDirectedRetry = false
              and notification.notificationRetry.nextRetryAt <= :currentTime
            order by notification.notificationRetry.nextRetryAt asc
            """)
    List<String> findDueRetryWaitRequestIds(
            @Param("retryWaitStatus") NotificationStatus retryWaitStatus,
            @Param("currentTime") LocalDateTime currentTime,
            Pageable pageable
    );

    @Query("""
            select notification
            from NotificationEntity notification
            where notification.status = :status
            order by notification.notificationRetry.lastAttemptAt desc, notification.id desc
            """)
    List<NotificationEntity> findAllByStatus(
            @Param("status") NotificationStatus status,
            Pageable pageable
    );

    @Query("""
            select notification
            from NotificationEntity notification
            where notification.requesterId = :requesterId
              and notification.notificationDate.requestedAt >= :from
              and notification.notificationDate.requestedAt < :toExclusive
            order by notification.notificationDate.requestedAt desc, notification.id desc
            """)
    List<NotificationEntity> findFirstRecentPage(
            @Param("requesterId") String requesterId,
            @Param("from") LocalDateTime from,
            @Param("toExclusive") LocalDateTime toExclusive,
            Pageable pageable
    );

    @Query("""
            select notification
            from NotificationEntity notification
            where notification.requesterId = :requesterId
              and notification.notificationDate.requestedAt >= :from
              and notification.notificationDate.requestedAt < :toExclusive
              and (
                    notification.notificationDate.requestedAt < :cursorRequestedAt
                    or (
                        notification.notificationDate.requestedAt = :cursorRequestedAt
                        and notification.id < :cursorId
                    )
                  )
            order by notification.notificationDate.requestedAt desc, notification.id desc
            """)
    List<NotificationEntity> findNextRecentPage(
            @Param("requesterId") String requesterId,
            @Param("from") LocalDateTime from,
            @Param("toExclusive") LocalDateTime toExclusive,
            @Param("cursorRequestedAt") LocalDateTime cursorRequestedAt,
            @Param("cursorId") Long cursorId,
            Pageable pageable
    );

    @Query("""
            select notification
            from NotificationEntity notification
            where notification.requesterId = :requesterId
              and notification.notificationDate.requestedAt >= :from
              and notification.notificationDate.requestedAt < :toExclusive
              and notification.status in :statuses
            order by notification.notificationDate.requestedAt desc, notification.id desc
            """)
    List<NotificationEntity> findFirstRecentPageByStatuses(
            @Param("requesterId") String requesterId,
            @Param("from") LocalDateTime from,
            @Param("toExclusive") LocalDateTime toExclusive,
            @Param("statuses") List<NotificationStatus> statuses,
            Pageable pageable
    );

    @Query("""
            select notification
            from NotificationEntity notification
            where notification.requesterId = :requesterId
              and notification.notificationDate.requestedAt >= :from
              and notification.notificationDate.requestedAt < :toExclusive
              and notification.status in :statuses
              and (
                    notification.notificationDate.requestedAt < :cursorRequestedAt
                    or (
                        notification.notificationDate.requestedAt = :cursorRequestedAt
                        and notification.id < :cursorId
                    )
                  )
            order by notification.notificationDate.requestedAt desc, notification.id desc
            """)
    List<NotificationEntity> findNextRecentPageByStatuses(
            @Param("requesterId") String requesterId,
            @Param("from") LocalDateTime from,
            @Param("toExclusive") LocalDateTime toExclusive,
            @Param("statuses") List<NotificationStatus> statuses,
            @Param("cursorRequestedAt") LocalDateTime cursorRequestedAt,
            @Param("cursorId") Long cursorId,
            Pageable pageable
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select notification
            from NotificationEntity notification
            where notification.status in :terminalStatuses
              and notification.notificationDate.requestedAt < :cutoff
            order by notification.notificationDate.requestedAt asc, notification.id asc
            """)
    List<NotificationEntity> findPurgeable(
            @Param("terminalStatuses") List<NotificationStatus> terminalStatuses,
            @Param("cutoff") LocalDateTime cutoff,
            Pageable pageable
    );

    @Transactional
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            delete from NotificationEntity notification
            where notification.requestId in :requestIds
              and notification.status in :terminalStatuses
              and notification.notificationDate.requestedAt < :cutoff
            """)
    int deletePurgeableByRequestIds(
            @Param("requestIds") List<String> requestIds,
            @Param("terminalStatuses") List<NotificationStatus> terminalStatuses,
            @Param("cutoff") LocalDateTime cutoff
    );

    @Query("""
            select count(notification)
            from NotificationEntity notification
            where notification.status in :terminalStatuses
              and notification.notificationDate.requestedAt < :cutoff
            """)
    long countPurgeable(
            @Param("terminalStatuses") List<NotificationStatus> terminalStatuses,
            @Param("cutoff") LocalDateTime cutoff
    );

    @Query("""
            select min(notification.notificationDate.requestedAt)
            from NotificationEntity notification
            where notification.status in :terminalStatuses
              and notification.notificationDate.requestedAt < :cutoff
            """)
    Optional<LocalDateTime> findOldestPurgeableRequestedAt(
            @Param("terminalStatuses") List<NotificationStatus> terminalStatuses,
            @Param("cutoff") LocalDateTime cutoff
    );

    long countByStatus(NotificationStatus status);

    @Transactional
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update NotificationEntity notification
            set notification.status = :pendingStatus,
                notification.notificationRetry.retryCount = 0,
                notification.notificationRetry.lastError = null,
                notification.notificationRetry.lastAttemptAt = null,
                notification.notificationRetry.nextRetryAt = null,
                notification.notificationRetry.processingStartedAt = null,
                notification.notificationRetry.processingAttemptId = null,
                notification.notificationRetry.serverDirectedRetry = false
            where notification.requestId = :requestId
              and notification.status = :deadStatus
            """)
    int resetDeadForRetry(
            @Param("requestId") String requestId,
            @Param("deadStatus") NotificationStatus deadStatus,
            @Param("pendingStatus") NotificationStatus pendingStatus
    );

    @Query("""
            select notification.requestId
            from NotificationEntity notification
            where notification.status = :retryWaitStatus
              and notification.notificationRetry.serverDirectedRetry = true
              and notification.notificationRetry.nextRetryAt <= :currentTime
            order by notification.notificationRetry.nextRetryAt asc
            """)
    List<String> findDueServerDirectedRetryRequestIds(
            @Param("retryWaitStatus") NotificationStatus retryWaitStatus,
            @Param("currentTime") LocalDateTime currentTime,
            Pageable pageable
    );

    @Transactional
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update NotificationEntity notification
            set notification.status = :pendingStatus,
                notification.notificationRetry.nextRetryAt = null,
                notification.notificationRetry.serverDirectedRetry = false
            where notification.requestId = :requestId
              and notification.status = :retryWaitStatus
              and notification.notificationRetry.serverDirectedRetry = true
              and notification.notificationRetry.nextRetryAt <= :currentTime
            """)
    int prepareServerDirectedRetryForDispatch(
            @Param("requestId") String requestId,
            @Param("retryWaitStatus") NotificationStatus retryWaitStatus,
            @Param("pendingStatus") NotificationStatus pendingStatus,
            @Param("currentTime") LocalDateTime currentTime
    );
}
