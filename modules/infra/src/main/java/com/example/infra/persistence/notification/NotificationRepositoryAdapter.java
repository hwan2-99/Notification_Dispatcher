package com.example.infra.persistence.notification;

import com.example.domain.notification.application.port.out.NotificationRepository;
import com.example.domain.notification.entity.Notification;
import com.example.global.exception.BusinessException;
import com.example.global.exception.ErrorCode;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class NotificationRepositoryAdapter implements NotificationRepository {

    private final NotificationJpaRepository notificationJpaRepository;

    @Override
    public Notification save(Notification notification) {
        try {
            NotificationJpaEntity savedEntity = notificationJpaRepository.saveAndFlush(NotificationJpaEntity.from(notification));
            return savedEntity.toDomain();
        } catch (DataIntegrityViolationException exception) {
            throw new BusinessException(ErrorCode.DUPLICATE_NOTIFICATION);
        }
    }

    @Override
    public Optional<Notification> findByRequestId(String requestId) {
        return notificationJpaRepository.findByRequestId(requestId).map(NotificationJpaEntity::toDomain);
    }

    @Override
    public boolean existsByRequestId(String requestId) {
        return notificationJpaRepository.existsByRequestId(requestId);
    }
}
