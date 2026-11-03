package com.example.domain.notification.repository;

import com.example.domain.notification.entity.Notification;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface NotificationRepository extends JpaRepository<Notification, Long> {

    Optional<Notification> findByRequestId(String requestId);

    boolean existsByRequestId(String requestId);
}
