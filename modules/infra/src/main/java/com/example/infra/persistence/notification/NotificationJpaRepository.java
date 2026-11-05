package com.example.infra.persistence.notification;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface NotificationJpaRepository extends JpaRepository<NotificationJpaEntity, Long> {

    Optional<NotificationJpaEntity> findByRequestId(String requestId);

    boolean existsByRequestId(String requestId);
}
