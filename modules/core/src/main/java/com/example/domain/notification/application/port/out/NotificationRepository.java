package com.example.domain.notification.application.port.out;

import com.example.domain.notification.entity.Notification;
import com.example.domain.notification.entity.NotificationStatus;
import com.example.domain.notification.application.NotificationCursor;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface NotificationRepository {

    Notification save(Notification notification);

    Optional<Notification> findByRequestId(String requestId);

    boolean existsByRequestId(String requestId);

    boolean claimForSending(String requestId, String processingAttemptId, LocalDateTime processingStartedAt);

    boolean markAsSent(String requestId, String processingAttemptId, LocalDateTime sentAt);

    Optional<Notification> findClaimedForUpdate(String requestId, String processingAttemptId);

    int recoverStaleProcessing(LocalDateTime cutoff, LocalDateTime recoveredAt, String errorMessage);

    List<String> findDueRetryWaitRequestIds(LocalDateTime currentTime, int limit);

    List<Notification> findByStatus(NotificationStatus status, int page, int size);

    List<Notification> findRecentByRequester(
            String requesterId,
            LocalDateTime from,
            LocalDateTime toExclusive,
            List<NotificationStatus> statuses,
            NotificationCursor cursor,
            int limit
    );

    List<String> findPurgeableRequestIds(LocalDateTime cutoff, int limit);

    int deletePurgeableByRequestIds(List<String> requestIds, LocalDateTime cutoff);

    long countPurgeable(LocalDateTime cutoff);

    Optional<LocalDateTime> findOldestPurgeableRequestedAt(LocalDateTime cutoff);

    long countByStatus(NotificationStatus status);

    boolean resetDeadForRetry(String requestId);

    List<String> findDueServerDirectedRetryRequestIds(LocalDateTime currentTime, int limit);

    boolean prepareServerDirectedRetryForDispatch(String requestId, LocalDateTime currentTime);
}
