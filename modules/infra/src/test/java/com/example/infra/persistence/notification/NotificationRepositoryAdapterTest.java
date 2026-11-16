package com.example.infra.persistence.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.domain.notification.entity.Notification;
import com.example.domain.notification.entity.NotificationChannel;
import com.example.domain.notification.entity.NotificationStatus;
import com.example.global.exception.BusinessException;
import com.example.global.exception.ErrorCode;
import com.example.infra.config.JpaConfig;
import java.time.LocalDateTime;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.transaction.TestTransaction;

@DataJpaTest
@ContextConfiguration(classes = NotificationRepositoryAdapterTest.TestApplication.class)
@Import({JpaConfig.class, NotificationRepositoryAdapter.class})
class NotificationRepositoryAdapterTest {

    private static final String REQUEST_ID = "order-1001-payment-completed";
    private static final LocalDateTime REQUESTED_AT = LocalDateTime.of(2026, 11, 2, 12, 0);
    private static final LocalDateTime PROCESSING_STARTED_AT = LocalDateTime.of(2026, 11, 2, 12, 1);

    @Autowired
    private com.example.domain.notification.application.port.out.NotificationRepository notificationRepository;

    @Autowired
    private NotificationRepository notificationJpaRepository;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @AfterEach
    void tearDown() {
        if (!TestTransaction.isActive()) {
            notificationJpaRepository.deleteAll();
        }
    }

    @Test
    void 알림을_저장하고_요청_아이디로_조회할_수_있다() {
        Notification notification = createNotification();

        Notification savedNotification = notificationRepository.save(notification);
        Notification foundNotification = notificationRepository.findByRequestId(REQUEST_ID).orElseThrow();
        NotificationEntity persistedEntity = notificationJpaRepository.findByRequestId(REQUEST_ID).orElseThrow();

        assertThat(savedNotification.getId()).isNotNull();
        assertThat(foundNotification.getId()).isEqualTo(savedNotification.getId());
        assertThat(foundNotification.getRequestId()).isEqualTo(REQUEST_ID);
        assertThat(persistedEntity.getCreatedAt()).isNotNull();
        assertThat(persistedEntity.getUpdatedAt()).isNotNull();
    }

    @Test
    void 요청_아이디로_알림_존재_여부를_확인할_수_있다() {
        notificationRepository.save(createNotification());

        boolean exists = notificationRepository.existsByRequestId(REQUEST_ID);
        boolean notExists = notificationRepository.existsByRequestId("not-exists");

        assertThat(exists).isTrue();
        assertThat(notExists).isFalse();
    }

    @Test
    void 알림_발송_상태를_저장할_수_있다() {
        notificationRepository.save(createNotification());
        assertThat(notificationRepository.claimForSending(REQUEST_ID, PROCESSING_STARTED_AT)).isTrue();
        Notification notification = notificationRepository.findByRequestId(REQUEST_ID).orElseThrow();
        LocalDateTime sentAt = LocalDateTime.of(2026, 11, 2, 12, 1);
        notification.markAsSent(sentAt);

        notificationRepository.save(notification);
        Notification foundNotification = notificationRepository.findByRequestId(REQUEST_ID).orElseThrow();

        assertThat(foundNotification.isSent()).isTrue();
        assertThat(foundNotification.getNotificationDate().getSentAt()).isEqualTo(sentAt);
    }

    @Test
    void 재시도_대기_상태와_실패_정보를_저장할_수_있다() {
        notificationRepository.save(createNotification());
        assertThat(notificationRepository.claimForSending(REQUEST_ID, PROCESSING_STARTED_AT)).isTrue();
        Notification notification = notificationRepository.findByRequestId(REQUEST_ID).orElseThrow();
        LocalDateTime attemptedAt = LocalDateTime.of(2026, 11, 16, 12, 0);
        LocalDateTime nextRetryAt = attemptedAt.plusSeconds(5);
        notification.markAsRetryWait("Mock API 503", attemptedAt, nextRetryAt);

        notificationRepository.save(notification);
        Notification foundNotification = notificationRepository.findByRequestId(REQUEST_ID).orElseThrow();

        assertThat(foundNotification.getStatus()).isEqualTo(NotificationStatus.RETRY_WAIT);
        assertThat(foundNotification.getNotificationRetry().getRetryCount()).isEqualTo(1);
        assertThat(foundNotification.getNotificationRetry().getLastError()).isEqualTo("Mock API 503");
        assertThat(foundNotification.getNotificationRetry().getLastAttemptAt()).isEqualTo(attemptedAt);
        assertThat(foundNotification.getNotificationRetry().getNextRetryAt()).isEqualTo(nextRetryAt);
    }

    @Test
    void 대기_중인_알림은_한_번만_선점할_수_있다() {
        notificationRepository.save(createNotification());

        boolean firstClaim = notificationRepository.claimForSending(REQUEST_ID, PROCESSING_STARTED_AT);
        boolean secondClaim = notificationRepository.claimForSending(REQUEST_ID, PROCESSING_STARTED_AT.plusSeconds(1));
        Notification claimedNotification = notificationRepository.findByRequestId(REQUEST_ID).orElseThrow();

        assertThat(firstClaim).isTrue();
        assertThat(secondClaim).isFalse();
        assertThat(claimedNotification.getStatus()).isEqualTo(NotificationStatus.PROCESSING);
        assertThat(claimedNotification.getNotificationRetry().getProcessingStartedAt()).isEqualTo(PROCESSING_STARTED_AT);
    }

    @Test
    void 재시도_시간이_지난_알림은_다시_선점할_수_있다() {
        notificationRepository.save(createNotification());
        assertThat(notificationRepository.claimForSending(REQUEST_ID, PROCESSING_STARTED_AT)).isTrue();
        Notification notification = notificationRepository.findByRequestId(REQUEST_ID).orElseThrow();
        LocalDateTime nextRetryAt = PROCESSING_STARTED_AT.plusSeconds(5);
        notification.markAsRetryWait("Mock API 503", PROCESSING_STARTED_AT.plusSeconds(1), nextRetryAt);
        notificationRepository.save(notification);

        boolean beforeDue = notificationRepository.claimForSending(REQUEST_ID, nextRetryAt.minusNanos(1));
        boolean afterDue = notificationRepository.claimForSending(REQUEST_ID, nextRetryAt);
        Notification claimedNotification = notificationRepository.findByRequestId(REQUEST_ID).orElseThrow();

        assertThat(beforeDue).isFalse();
        assertThat(afterDue).isTrue();
        assertThat(claimedNotification.getStatus()).isEqualTo(NotificationStatus.PROCESSING);
        assertThat(claimedNotification.getNotificationRetry().getProcessingStartedAt()).isEqualTo(nextRetryAt);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void 발송_처리_트랜잭션이_실패하면_선점_상태가_롤백된다() {
        notificationRepository.save(createNotification());
        TransactionTemplate transactionTemplate = new TransactionTemplate(transactionManager);

        assertThatThrownBy(() -> transactionTemplate.executeWithoutResult(status -> {
            assertThat(notificationRepository.claimForSending(REQUEST_ID, PROCESSING_STARTED_AT)).isTrue();
            throw new IllegalStateException("발송 실패");
        })).isInstanceOf(IllegalStateException.class);

        Notification notification = notificationRepository.findByRequestId(REQUEST_ID).orElseThrow();
        assertThat(notification.getStatus()).isEqualTo(NotificationStatus.PENDING);
    }

    @Test
    void 동일한_요청_아이디로_알림을_중복_저장할_수_없다() {
        notificationRepository.save(createNotification());

        assertThatThrownBy(() -> notificationRepository.save(createNotification()))
                .isInstanceOfSatisfying(BusinessException.class, exception -> assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.DUPLICATE_NOTIFICATION));
    }

    private Notification createNotification() {
        return Notification.create(REQUEST_ID, "user@example.com", NotificationChannel.EMAIL, "결제 완료", "주문 결제가 완료되었습니다.", REQUESTED_AT);
    }

    @SpringBootConfiguration
    @EnableAutoConfiguration
    static class TestApplication {
    }
}
