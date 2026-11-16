package com.example.infra.persistence.notification;

import com.example.domain.notification.entity.NotificationStatus;
import java.time.LocalDateTime;
import java.util.Optional;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.JpaRepository;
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
                notification.notificationRetry.processingStartedAt = :processingStartedAt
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
            @Param("processingStartedAt") LocalDateTime processingStartedAt
    );
}
