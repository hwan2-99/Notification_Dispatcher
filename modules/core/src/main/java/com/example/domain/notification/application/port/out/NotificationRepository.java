package com.example.domain.notification.application.port.out;

import com.example.domain.notification.entity.Notification;
import java.time.LocalDateTime;
import java.util.Optional;

public interface NotificationRepository {

    Notification save(Notification notification);

    Optional<Notification> findByRequestId(String requestId);

    boolean existsByRequestId(String requestId);

    boolean claimForSending(String requestId, LocalDateTime processingStartedAt);
}
