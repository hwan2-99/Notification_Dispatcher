package com.example.domain.notification.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.domain.notification.application.port.out.NotificationOutboxRepository;
import com.example.domain.notification.outbox.NotificationOutbox;
import com.example.domain.notification.outbox.NotificationOutboxDispatch;
import com.example.domain.notification.outbox.NotificationOutboxEvent;
import com.example.domain.notification.outbox.NotificationOutboxSchedule;
import com.example.domain.notification.outbox.NotificationOutboxState;
import com.example.domain.notification.outbox.NotificationOutboxStatus;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class NotificationOutboxServiceTest {

    @Mock
    private NotificationOutboxRepository outboxRepository;

    @InjectMocks
    private NotificationOutboxService outboxService;

    @Test
    void 알림_이벤트를_Outbox에_저장한다() {
        when(outboxRepository.save(any(NotificationOutbox.class))).thenAnswer(invocation -> invocation.getArgument(0));

        outboxService.append("request-1");

        verify(outboxRepository).save(any(NotificationOutbox.class));
    }

    @Test
    void 기존_Outbox를_재발행_대기_상태로_초기화한다() {
        when(outboxRepository.requeue(eq("request-1"), any())).thenReturn(true);

        outboxService.requeue("request-1");

        verify(outboxRepository).requeue(eq("request-1"), any());
    }

    @Test
    void 재발행할_Outbox가_없으면_실패한다() {
        when(outboxRepository.requeue(eq("request-1"), any())).thenReturn(false);

        assertThatThrownBy(() -> outboxService.requeue("request-1"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("request-1");
    }

    @Test
    void 발행_가능한_Outbox를_조건부로_선점한다() {
        NotificationOutbox claimed = processingOutbox(1, 0);
        when(outboxRepository.findDispatchableIds(any(), any(), eq(100))).thenReturn(List.of(1L, 2L));
        when(outboxRepository.claimAll(eq(List.of(1L, 2L)), any(), any())).thenReturn(1);
        when(outboxRepository.findClaimed(eq(List.of(1L, 2L)), any())).thenReturn(List.of(claimed));

        List<NotificationOutbox> result = outboxService.claimDispatchable(Duration.ofSeconds(30), 100);

        assertThat(result).containsExactly(claimed);
    }

    @Test
    void 발행_가능한_Outbox가_없으면_선점_쿼리를_실행하지_않는다() {
        when(outboxRepository.findDispatchableIds(any(), any(), eq(100))).thenReturn(List.of());

        assertThat(outboxService.claimDispatchable(Duration.ofSeconds(30), 100)).isEmpty();
    }

    @Test
    void Kafka_발행_성공을_Outbox에_기록한다() {
        NotificationOutbox outbox = processingOutbox(1, 0);
        when(outboxRepository.markPublished(eq(1L), eq(outbox.dispatch().schedule().processingStartedAt()), any())).thenReturn(true);

        assertThat(outboxService.markPublished(outbox)).isTrue();
    }

    @Test
    void 같은_작업에서_발행한_Outbox를_한_번에_완료한다() {
        NotificationOutbox first = processingOutbox(1, 0);
        NotificationOutbox second = processingOutbox(2, 0);
        when(outboxRepository.markPublishedAll(eq(List.of(1L, 2L)), eq(first.dispatch().schedule().processingStartedAt()), any())).thenReturn(2);

        assertThat(outboxService.markPublished(List.of(first, second))).isEqualTo(2);
    }

    @Test
    void 최대_횟수_전의_발행_실패는_재시도_대기로_저장한다() {
        NotificationOutbox outbox = processingOutbox(1, 0);
        when(outboxRepository.markRetryWait(eq(1L), eq(outbox.dispatch().schedule().processingStartedAt()), eq("broker unavailable"), any(), eq(3))).thenReturn(true);

        assertThat(outboxService.markFailed(outbox, "broker unavailable", Duration.ofSeconds(5), 3)).isTrue();
    }

    @Test
    void 최대_횟수의_발행_실패는_DEAD로_저장한다() {
        NotificationOutbox outbox = processingOutbox(1, 2);
        when(outboxRepository.markDead(1L, outbox.dispatch().schedule().processingStartedAt(), "broker unavailable", 3)).thenReturn(true);

        assertThat(outboxService.markFailed(outbox, "broker unavailable", Duration.ofSeconds(5), 3)).isTrue();
    }

    @Test
    void Outbox_선점_설정값을_검증한다() {
        assertThatThrownBy(() -> outboxService.claimDispatchable(Duration.ZERO, 100))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("processingTimeout은 0보다 커야 합니다.");
        assertThatThrownBy(() -> outboxService.claimDispatchable(Duration.ofSeconds(30), 0))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("batchSize는 0보다 커야 합니다.");
    }

    private NotificationOutbox processingOutbox(long id, int attemptCount) {
        return new NotificationOutbox(
                id,
                new NotificationOutboxEvent("event-" + id, "request-" + id, NotificationOutbox.NOTIFICATION_REQUESTED),
                new NotificationOutboxDispatch(
                        new NotificationOutboxState(NotificationOutboxStatus.PROCESSING, attemptCount, null),
                        new NotificationOutboxSchedule(null, null, LocalDateTime.of(2026, 11, 17, 12, 0))
                )
        );
    }
}
