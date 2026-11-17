package com.example.infra.persistence.outbox;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.domain.notification.application.port.out.NotificationOutboxRepository;
import com.example.domain.notification.outbox.NotificationOutbox;
import com.example.domain.notification.outbox.NotificationOutboxDispatch;
import com.example.domain.notification.outbox.NotificationOutboxEvent;
import com.example.domain.notification.outbox.NotificationOutboxSchedule;
import com.example.domain.notification.outbox.NotificationOutboxState;
import com.example.domain.notification.outbox.NotificationOutboxStatus;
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
@ContextConfiguration(classes = NotificationOutboxRepositoryAdapterTest.TestApplication.class)
@Import({JpaConfig.class, NotificationOutboxRepositoryAdapter.class})
class NotificationOutboxRepositoryAdapterTest {

    private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 11, 17, 12, 0);

    @Autowired
    private NotificationOutboxRepository outboxRepository;

    @Test
    void PENDING_Outbox를_한_번만_선점하고_발행_완료할_수_있다() {
        NotificationOutbox saved = outboxRepository.save(NotificationOutbox.pending("request-1", CREATED_AT));
        LocalDateTime processingStartedAt = CREATED_AT.plusSeconds(1);

        assertThat(outboxRepository.findDispatchableIds(processingStartedAt, CREATED_AT.minusSeconds(30), 100)).containsExactly(saved.id());
        assertThat(outboxRepository.claim(saved.id(), processingStartedAt, CREATED_AT.minusSeconds(30))).isTrue();
        assertThat(outboxRepository.claim(saved.id(), processingStartedAt.plusSeconds(1), CREATED_AT.minusSeconds(29))).isFalse();

        NotificationOutbox claimed = outboxRepository.findById(saved.id()).orElseThrow();
        assertThat(claimed.dispatch().state().status()).isEqualTo(NotificationOutboxStatus.PROCESSING);
        assertThat(claimed.dispatch().state().attemptCount()).isZero();
        assertThat(claimed.dispatch().schedule().processingStartedAt()).isEqualTo(processingStartedAt);

        assertThat(outboxRepository.markPublished(saved.id(), processingStartedAt, processingStartedAt.plusSeconds(1))).isTrue();
        NotificationOutbox published = outboxRepository.findById(saved.id()).orElseThrow();
        assertThat(published.dispatch().state().status()).isEqualTo(NotificationOutboxStatus.PUBLISHED);
        assertThat(published.dispatch().schedule().publishedAt()).isEqualTo(processingStartedAt.plusSeconds(1));
        assertThat(published.dispatch().schedule().processingStartedAt()).isNull();
    }

    @Test
    void Kafka_발행_실패를_재시도_대기로_저장하고_다시_선점한다() {
        NotificationOutbox saved = outboxRepository.save(NotificationOutbox.pending("request-1", CREATED_AT));
        LocalDateTime firstProcessingAt = CREATED_AT.plusSeconds(1);
        assertThat(outboxRepository.claim(saved.id(), firstProcessingAt, CREATED_AT.minusSeconds(30))).isTrue();

        LocalDateTime nextAttemptAt = firstProcessingAt.plusSeconds(5);
        assertThat(outboxRepository.markRetryWait(saved.id(), firstProcessingAt, "broker unavailable", nextAttemptAt, 3)).isTrue();
        assertThat(outboxRepository.findDispatchableIds(nextAttemptAt.minusNanos(1), CREATED_AT, 100)).isEmpty();
        assertThat(outboxRepository.findDispatchableIds(nextAttemptAt, CREATED_AT, 100)).containsExactly(saved.id());
        assertThat(outboxRepository.claim(saved.id(), nextAttemptAt, CREATED_AT)).isTrue();

        NotificationOutbox retried = outboxRepository.findById(saved.id()).orElseThrow();
        assertThat(retried.dispatch().state().status()).isEqualTo(NotificationOutboxStatus.PROCESSING);
        assertThat(retried.dispatch().state().attemptCount()).isEqualTo(1);
    }

    @Test
    void 최대_발행_횟수를_소진하면_Outbox를_DEAD로_전환한다() {
        NotificationOutbox saved = outboxRepository.save(new NotificationOutbox(
                null,
                new NotificationOutboxEvent("event-1", "request-1", NotificationOutbox.NOTIFICATION_REQUESTED),
                new NotificationOutboxDispatch(
                        new NotificationOutboxState(NotificationOutboxStatus.PROCESSING, 2, null),
                        new NotificationOutboxSchedule(null, null, CREATED_AT)
                )
        ));

        assertThat(outboxRepository.markDead(saved.id(), CREATED_AT, "broker unavailable", 3)).isTrue();

        NotificationOutbox dead = outboxRepository.findById(saved.id()).orElseThrow();
        assertThat(dead.dispatch().state().status()).isEqualTo(NotificationOutboxStatus.DEAD);
        assertThat(dead.dispatch().state().attemptCount()).isEqualTo(3);
        assertThat(dead.dispatch().state().lastError()).isEqualTo("broker unavailable");
    }

    @Test
    void lease가_만료된_PROCESSING_Outbox를_재선점하고_이전_작업자의_결과를_거부한다() {
        NotificationOutbox saved = outboxRepository.save(NotificationOutbox.pending("request-1", CREATED_AT));
        LocalDateTime firstProcessingAt = CREATED_AT.plusSeconds(1);
        assertThat(outboxRepository.claim(saved.id(), firstProcessingAt, CREATED_AT.minusSeconds(30))).isTrue();

        LocalDateTime secondProcessingAt = firstProcessingAt.plusSeconds(31);
        assertThat(outboxRepository.claim(saved.id(), secondProcessingAt, firstProcessingAt.plusSeconds(30))).isTrue();
        assertThat(outboxRepository.markPublished(saved.id(), firstProcessingAt, secondProcessingAt)).isFalse();
        assertThat(outboxRepository.markPublished(saved.id(), secondProcessingAt, secondProcessingAt.plusSeconds(1))).isTrue();
    }

    @SpringBootConfiguration
    @EnableAutoConfiguration
    static class TestApplication {
    }
}
