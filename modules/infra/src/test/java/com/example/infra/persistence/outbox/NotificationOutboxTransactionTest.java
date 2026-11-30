package com.example.infra.persistence.outbox;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.domain.notification.application.NotificationAdminService;
import com.example.domain.notification.application.NotificationOutboxService;
import com.example.domain.notification.application.port.out.NotificationOutboxRepository;
import com.example.domain.notification.entity.Notification;
import com.example.domain.notification.entity.NotificationChannel;
import com.example.domain.notification.entity.NotificationStatus;
import com.example.infra.config.JpaConfig;
import com.example.infra.persistence.notification.NotificationRepository;
import com.example.infra.persistence.notification.NotificationRepositoryAdapter;
import java.time.LocalDateTime;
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

@DataJpaTest
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@ContextConfiguration(classes = NotificationOutboxTransactionTest.TestApplication.class)
@Import({
        JpaConfig.class,
        NotificationRepositoryAdapter.class,
        NotificationOutboxRepositoryAdapter.class,
        NotificationOutboxService.class,
        NotificationAdminService.class
})
class NotificationOutboxTransactionTest {

    @Autowired
    private com.example.domain.notification.application.port.out.NotificationRepository notificationRepository;

    @Autowired
    private NotificationOutboxRepository outboxRepository;

    @Autowired
    private NotificationRepository notificationJpaRepository;

    @Autowired
    private NotificationOutboxJpaRepository outboxJpaRepository;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private NotificationAdminService notificationAdminService;

    @Test
    void Outbox_저장에_실패하면_같은_트랜잭션의_알림_저장도_롤백된다() {
        TransactionTemplate transactionTemplate = new TransactionTemplate(transactionManager);

        assertThatThrownBy(() -> transactionTemplate.executeWithoutResult(status -> {
            notificationRepository.save(Notification.create("request-1", "requester-1", "user@example.com", NotificationChannel.EMAIL, "제목", "내용", LocalDateTime.of(2026, 11, 17, 12, 0)));
            outboxRepository.save(com.example.domain.notification.outbox.NotificationOutbox.pending("request-1", LocalDateTime.of(2026, 11, 17, 12, 0)));
            throw new IllegalStateException("outbox 저장 실패");
        })).isInstanceOf(IllegalStateException.class);

        assertThat(notificationJpaRepository.count()).isZero();
        assertThat(outboxJpaRepository.count()).isZero();
    }

    @Test
    void 재발행할_Outbox가_없으면_DEAD_알림의_상태_변경도_롤백된다() {
        TransactionTemplate transactionTemplate = new TransactionTemplate(transactionManager);
        transactionTemplate.executeWithoutResult(status -> notificationRepository.save(Notification.restore(
                null,
                "request-1",
                "requester-1",
                "user@example.com",
                NotificationChannel.EMAIL,
                "제목",
                "내용",
                NotificationStatus.DEAD,
                LocalDateTime.of(2026, 11, 17, 12, 0),
                null,
                3,
                "재시도 소진",
                LocalDateTime.of(2026, 11, 17, 12, 10),
                null
        )));

        assertThatThrownBy(() -> notificationAdminService.retryDeadNotification("request-1"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("request-1");

        assertThat(notificationRepository.findByRequestId("request-1").orElseThrow().getStatus())
                .isEqualTo(NotificationStatus.DEAD);
    }

    @SpringBootConfiguration
    @EnableAutoConfiguration
    static class TestApplication {
    }
}
