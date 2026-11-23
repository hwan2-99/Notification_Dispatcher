package com.example.infra.persistence.notification;

import com.example.domain.notification.entity.Notification;
import com.example.domain.notification.entity.NotificationStatus;
import com.example.global.exception.BusinessException;
import com.example.global.exception.ErrorCode;
import java.time.LocalDateTime;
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

    private final NotificationRepository notificationJpaRepository;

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
