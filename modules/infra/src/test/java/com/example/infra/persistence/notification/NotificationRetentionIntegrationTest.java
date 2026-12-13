package com.example.infra.persistence.notification;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.domain.notification.application.NotificationRetentionService;
import com.example.domain.notification.application.NotificationRetentionService.RetentionBacklog;
import com.example.domain.notification.application.NotificationRetentionService.RetentionResult;
import com.example.domain.notification.application.port.out.NotificationOutboxRepository;
import com.example.domain.notification.entity.Notification;
import com.example.domain.notification.entity.NotificationChannel;
import com.example.domain.notification.entity.NotificationStatus;
import com.example.domain.notification.outbox.NotificationOutbox;
import com.example.infra.config.JpaConfig;
import com.example.infra.persistence.outbox.NotificationOutboxJpaRepository;
import com.example.infra.persistence.outbox.NotificationOutboxRepositoryAdapter;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ContextConfiguration;

@DataJpaTest
@ContextConfiguration(classes = NotificationRetentionIntegrationTest.TestApplication.class)
@Import({
        JpaConfig.class,
        NotificationRepositoryAdapter.class,
        NotificationOutboxRepositoryAdapter.class,
        NotificationRetentionService.class
})
class NotificationRetentionIntegrationTest {

    @Autowired
    private com.example.domain.notification.application.port.out.NotificationRepository notificationRepository;

    @Autowired
    private NotificationOutboxRepository outboxRepository;

    @Autowired
    private NotificationOutboxJpaRepository outboxJpaRepository;

    @Autowired
    private NotificationRetentionService notificationRetentionService;

    @Test
    void 보관_기간이_지난_종료_알림만_Outbox와_함께_삭제한다() {
        LocalDateTime oldRequestedAt = LocalDateTime.of(2026, 8, 1, 12, 0);
        notificationRepository.save(terminalNotification("old-sent", oldRequestedAt));
        notificationRepository.save(Notification.create(
                "old-pending", "requester-1", "user@example.com", NotificationChannel.EMAIL, "제목", "내용", oldRequestedAt
        ));
        outboxRepository.save(NotificationOutbox.pending("old-sent", oldRequestedAt));
        outboxRepository.save(NotificationOutbox.pending("old-pending", oldRequestedAt));

        RetentionResult result = notificationRetentionService.purge(Duration.ofDays(90), 1000);

        assertThat(result).isEqualTo(new RetentionResult(1, 1));
        assertThat(notificationRepository.findByRequestId("old-sent")).isEmpty();
        assertThat(notificationRepository.findByRequestId("old-pending")).isPresent();
        assertThat(outboxJpaRepository.count()).isEqualTo(1);
    }

    @Test
    void 남은_정리_대상과_가장_오래된_초과_보관_시간을_조회한다() {
        LocalDateTime oldestRequestedAt = LocalDateTime.of(2026, 8, 1, 12, 0);
        LocalDateTime recentRequestedAt = LocalDateTime.of(2026, 8, 15, 12, 0);
        notificationRepository.save(terminalNotification("oldest-sent", oldestRequestedAt));
        notificationRepository.save(terminalNotification("recent-failed", recentRequestedAt));
        notificationRepository.save(Notification.create(
                "old-pending", "requester-1", "user@example.com", NotificationChannel.EMAIL, "제목", "내용", oldestRequestedAt
        ));

        RetentionBacklog backlog = notificationRetentionService.inspect(Duration.ofDays(90));

        assertThat(backlog).isEqualTo(new RetentionBacklog(2, oldestRequestedAt, Duration.ofDays(31)));
    }

    private Notification terminalNotification(String requestId, LocalDateTime requestedAt) {
        return Notification.restore(
                null,
                requestId,
                "requester-1",
                "user@example.com",
                NotificationChannel.EMAIL,
                "제목",
                "내용",
                NotificationStatus.SENT,
                requestedAt,
                requestedAt.plusMinutes(1),
                0,
                null,
                requestedAt.plusMinutes(1),
                null,
                null,
                null,
                false
        );
    }

    @SpringBootConfiguration
    @EnableAutoConfiguration
    static class TestApplication {

        @Bean
        Clock clock() {
            return Clock.fixed(Instant.parse("2026-11-30T03:00:00Z"), ZoneId.of("Asia/Seoul"));
        }
    }
}
