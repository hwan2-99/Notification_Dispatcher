package com.example.domain.notification.application.port.out;

import com.example.domain.notification.entity.Notification;
import com.example.domain.notification.entity.NotificationStatus;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface NotificationRepository {

    Notification save(Notification notification);

    Optional<Notification> findByRequestId(String requestId);

    boolean existsByRequestId(String requestId);

    boolean claimForSending(String requestId, LocalDateTime processingStartedAt);

    boolean markAsSent(String requestId, LocalDateTime sentAt);

    int recoverStaleProcessing(LocalDateTime cutoff, LocalDateTime recoveredAt, String errorMessage);

    List<String> findDueRetryWaitRequestIds(LocalDateTime currentTime, int limit);

    List<Notification> findByStatus(NotificationStatus status, int page, int size);

    long countByStatus(NotificationStatus status);

    boolean resetDeadForRetry(String requestId);

    List<String> findDueServerDirectedRetryRequestIds(LocalDateTime currentTime, int limit);

    boolean prepareServerDirectedRetryForDispatch(String requestId, LocalDateTime currentTime);
}
