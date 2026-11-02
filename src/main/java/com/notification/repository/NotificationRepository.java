package com.notification.repository;

import com.notification.domain.notification.Notification;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface NotificationRepository extends JpaRepository<Notification, Long> {

    Optional<Notification> findByRequestId(String requestId);

    boolean existsByRequestId(String requestId);
}
