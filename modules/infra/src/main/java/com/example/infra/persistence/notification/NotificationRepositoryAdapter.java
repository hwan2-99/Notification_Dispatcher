package com.example.infra.persistence.notification;

import com.example.domain.notification.entity.Notification;
import com.example.domain.notification.entity.NotificationStatus;
import com.example.domain.notification.application.NotificationCursor;
import com.example.global.exception.BusinessException;
import com.example.global.exception.ErrorCode;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class NotificationRepositoryAdapter implements
        com.example.domain.notification.application.port.out.NotificationRepository {

    private static final List<NotificationStatus> TERMINAL_STATUSES = List.of(
            NotificationStatus.SENT,
            NotificationStatus.FAILED,
            NotificationStatus.DELIVERY_UNKNOWN,
            NotificationStatus.DEAD
    );

    private final NotificationRepository notificationJpaRepository;
    private final EntityManager entityManager;

    @Override
    public Notification save(Notification notification) {
        try {
            NotificationEntity savedEntity = notificationJpaRepository.saveAndFlush(NotificationEntity.from(notification));
            return savedEntity.toDomain();
        } catch (DataIntegrityViolationException exception) {
            throw new BusinessException(ErrorCode.DUPLICATE_NOTIFICATION);
        }
    }

    @Override
    public Optional<Notification> findByRequestId(String requestId) {
        return notificationJpaRepository.findByRequestId(requestId).map(NotificationEntity::toDomain);
    }

    @Override
    public boolean existsByRequestId(String requestId) {
        return notificationJpaRepository.existsByRequestId(requestId);
    }

    @Override
    public boolean claimForSending(String requestId, String processingAttemptId, LocalDateTime processingStartedAt) {
        int updatedRows = notificationJpaRepository.claimForSending(requestId, NotificationStatus.PENDING, NotificationStatus.RETRY_WAIT, NotificationStatus.PROCESSING, processingAttemptId, processingStartedAt);
        return updatedRows == 1;
    }

    @Override
    public boolean markAsSent(String requestId, String processingAttemptId, LocalDateTime sentAt) {
        return notificationJpaRepository.markAsSent(requestId, NotificationStatus.PROCESSING, NotificationStatus.SENT, processingAttemptId, sentAt) == 1;
    }

    @Override
    public Optional<Notification> findClaimedForUpdate(String requestId, String processingAttemptId) {
        return notificationJpaRepository.findClaimedForUpdate(requestId, NotificationStatus.PROCESSING, processingAttemptId)
                .map(NotificationEntity::toDomain);
    }

    @Override
    public int recoverStaleProcessing(LocalDateTime cutoff, LocalDateTime recoveredAt, String errorMessage) {
        return notificationJpaRepository.recoverStaleProcessing(NotificationStatus.PROCESSING, NotificationStatus.RETRY_WAIT, cutoff, recoveredAt, errorMessage);
    }

    @Override
    public List<String> findDueRetryWaitRequestIds(LocalDateTime currentTime, int limit) {
        return notificationJpaRepository.findDueRetryWaitRequestIds(NotificationStatus.RETRY_WAIT, currentTime, PageRequest.of(0, limit));
    }

    @Override
    public List<Notification> findByStatus(NotificationStatus status, int page, int size) {
        return notificationJpaRepository.findAllByStatus(status, PageRequest.of(page, size)).stream()
                .map(NotificationEntity::toDomain)
                .toList();
    }

    @Override
    public List<Notification> findRecentByRequester(
            String requesterId,
            LocalDateTime from,
            LocalDateTime toExclusive,
            List<NotificationStatus> statuses,
            NotificationCursor cursor,
            int limit
    ) {
        PageRequest pageRequest = PageRequest.of(0, limit);
        List<NotificationEntity> entities;
        if (statuses.isEmpty()) {
            entities = cursor == null
                    ? notificationJpaRepository.findFirstRecentPage(requesterId, from, toExclusive, pageRequest)
                    : notificationJpaRepository.findNextRecentPage(requesterId, from, toExclusive, cursor.lastRequestedAt(), cursor.lastId(), pageRequest);
        } else {
            if (statuses.size() == 1) {
                entities = cursor == null
                        ? notificationJpaRepository.findFirstRecentPageByStatuses(requesterId, from, toExclusive, statuses, pageRequest)
                        : notificationJpaRepository.findNextRecentPageByStatuses(requesterId, from, toExclusive, statuses, cursor.lastRequestedAt(), cursor.lastId(), pageRequest);
            } else {
                entities = findRecentByMultipleStatuses(requesterId, from, toExclusive, statuses, cursor, limit);
            }
        }
        return entities.stream().map(NotificationEntity::toDomain).toList();
    }

    @SuppressWarnings("unchecked")
    private List<NotificationEntity> findRecentByMultipleStatuses(
            String requesterId,
            LocalDateTime from,
            LocalDateTime toExclusive,
            List<NotificationStatus> statuses,
            NotificationCursor cursor,
            int limit
    ) {
        String cursorCondition = cursor == null ? "" : """
                  and (
                        notification.requested_at < :cursorRequestedAt
                        or (
                            notification.requested_at = :cursorRequestedAt
                            and notification.id < :cursorId
                        )
                      )
                """;
        List<String> statusPages = new ArrayList<>();
        for (int index = 0; index < statuses.size(); index++) {
            statusPages.add("""
                    select status_page_%1$d.*
                    from (
                        select notification.*
                        from notifications notification
                        where notification.requester_id = :requesterId
                          and notification.requested_at >= :from
                          and notification.requested_at < :toExclusive
                          and notification.status = :status%1$d
                    %2$s
                        order by notification.requested_at desc, notification.id desc
                        limit :branchLimit
                    ) status_page_%1$d
                    """.formatted(index, cursorCondition));
        }

        String sql = """
                select status_pages.*
                from (
                %s
                ) status_pages
                order by status_pages.requested_at desc, status_pages.id desc
                limit :resultLimit
                """.formatted(String.join("\nunion all\n", statusPages));
        Query query = entityManager.createNativeQuery(sql, NotificationEntity.class)
                .setParameter("requesterId", requesterId)
                .setParameter("from", from)
                .setParameter("toExclusive", toExclusive)
                .setParameter("branchLimit", limit)
                .setParameter("resultLimit", limit);
        if (cursor != null) {
            query.setParameter("cursorRequestedAt", cursor.lastRequestedAt());
            query.setParameter("cursorId", cursor.lastId());
        }
        for (int index = 0; index < statuses.size(); index++) {
            query.setParameter("status" + index, statuses.get(index).name());
        }
        return query.getResultList();
    }

    @Override
    public List<String> findPurgeableRequestIds(LocalDateTime cutoff, int limit) {
        return notificationJpaRepository.findPurgeable(TERMINAL_STATUSES, cutoff, PageRequest.of(0, limit)).stream()
                .map(NotificationEntity::getRequestId)
                .toList();
    }

    @Override
    public int deletePurgeableByRequestIds(List<String> requestIds, LocalDateTime cutoff) {
        return notificationJpaRepository.deletePurgeableByRequestIds(requestIds, TERMINAL_STATUSES, cutoff);
    }

    @Override
    public long countPurgeable(LocalDateTime cutoff) {
        return notificationJpaRepository.countPurgeable(TERMINAL_STATUSES, cutoff);
    }

    @Override
    public Optional<LocalDateTime> findOldestPurgeableRequestedAt(LocalDateTime cutoff) {
        return notificationJpaRepository.findOldestPurgeableRequestedAt(TERMINAL_STATUSES, cutoff);
    }

    @Override
    public long countByStatus(NotificationStatus status) {
        return notificationJpaRepository.countByStatus(status);
    }

    @Override
    public boolean resetDeadForRetry(String requestId) {
        return notificationJpaRepository.resetDeadForRetry(requestId, NotificationStatus.DEAD, NotificationStatus.PENDING) == 1;
    }

    @Override
    public List<String> findDueServerDirectedRetryRequestIds(LocalDateTime currentTime, int limit) {
        return notificationJpaRepository.findDueServerDirectedRetryRequestIds(NotificationStatus.RETRY_WAIT, currentTime, PageRequest.of(0, limit));
    }

    @Override
    public boolean prepareServerDirectedRetryForDispatch(String requestId, LocalDateTime currentTime) {
        return notificationJpaRepository.prepareServerDirectedRetryForDispatch(requestId, NotificationStatus.RETRY_WAIT, NotificationStatus.PENDING, currentTime) == 1;
    }
}
