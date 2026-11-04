package com.example.domain.notification.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.global.config.JpaConfig;
import com.example.domain.notification.entity.Notification;
import com.example.domain.notification.entity.NotificationChannel;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;

@DataJpaTest
@Import(JpaConfig.class)
class NotificationRepositoryTest {

    private static final String REQUEST_ID = "order-1001-payment-completed";
    private static final LocalDateTime REQUESTED_AT = LocalDateTime.of(2026, 11, 2, 12, 0);

    @Autowired
    private NotificationRepository notificationRepository;

    @Test
    void 알림을_저장하고_요청_아이디로_조회할_수_있다() {
        Notification notification = createNotification();

        Notification savedNotification = notificationRepository.saveAndFlush(notification);
        Notification foundNotification = notificationRepository.findByRequestId(REQUEST_ID).orElseThrow();

        assertThat(savedNotification.getId()).isNotNull();
        assertThat(foundNotification.getId()).isEqualTo(savedNotification.getId());
        assertThat(foundNotification.getRequestId()).isEqualTo(REQUEST_ID);
        assertThat(foundNotification.getCreatedAt()).isNotNull();
        assertThat(foundNotification.getUpdatedAt()).isNotNull();
    }

    @Test
    void 요청_아이디로_알림_존재_여부를_확인할_수_있다() {
        notificationRepository.saveAndFlush(createNotification());

        boolean exists = notificationRepository.existsByRequestId(REQUEST_ID);
        boolean notExists = notificationRepository.existsByRequestId("not-exists");

        assertThat(exists).isTrue();
        assertThat(notExists).isFalse();
    }

    @Test
    void 동일한_요청_아이디로_알림을_중복_저장할_수_없다() {
        notificationRepository.saveAndFlush(createNotification());

        assertThatThrownBy(() -> notificationRepository.saveAndFlush(createNotification()))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private Notification createNotification() {
        return Notification.create(NotificationRepositoryTest.REQUEST_ID, "user@example.com", NotificationChannel.EMAIL, "결제 완료", "주문 결제가 완료되었습니다.", REQUESTED_AT);
    }
}
