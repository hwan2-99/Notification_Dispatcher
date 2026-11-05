package com.example.infra.persistence.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.domain.notification.application.port.out.NotificationRepository;
import com.example.domain.notification.entity.Notification;
import com.example.domain.notification.entity.NotificationChannel;
import com.example.global.exception.BusinessException;
import com.example.global.exception.ErrorCode;
import com.example.infra.config.JpaConfig;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ContextConfiguration;

@DataJpaTest
@ContextConfiguration(classes = NotificationRepositoryAdapterTest.TestApplication.class)
@Import({JpaConfig.class, NotificationRepositoryAdapter.class})
class NotificationRepositoryAdapterTest {

    private static final String REQUEST_ID = "order-1001-payment-completed";
    private static final LocalDateTime REQUESTED_AT = LocalDateTime.of(2026, 11, 2, 12, 0);

    @Autowired
    private NotificationRepository notificationRepository;

    @Autowired
    private NotificationJpaRepository notificationJpaRepository;

    @Test
    void 알림을_저장하고_요청_아이디로_조회할_수_있다() {
        Notification notification = createNotification();

        Notification savedNotification = notificationRepository.save(notification);
        Notification foundNotification = notificationRepository.findByRequestId(REQUEST_ID).orElseThrow();
        NotificationJpaEntity persistedEntity = notificationJpaRepository.findByRequestId(REQUEST_ID).orElseThrow();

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
        Notification notification = notificationRepository.save(createNotification());
        LocalDateTime sentAt = LocalDateTime.of(2026, 11, 2, 12, 1);
        notification.markAsSent(sentAt);

        notificationRepository.save(notification);
        Notification foundNotification = notificationRepository.findByRequestId(REQUEST_ID).orElseThrow();

        assertThat(foundNotification.isSent()).isTrue();
        assertThat(foundNotification.getNotificationDate().getSentAt()).isEqualTo(sentAt);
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
