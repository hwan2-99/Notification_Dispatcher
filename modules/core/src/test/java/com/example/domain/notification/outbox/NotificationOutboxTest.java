package com.example.domain.notification.outbox;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;

class NotificationOutboxTest {

    @Test
    void 발행_대기_Outbox를_식별_정보와_발행_정보로_나누어_생성한다() {
        LocalDateTime nextAttemptAt = LocalDateTime.of(2026, 11, 17, 12, 0);

        NotificationOutbox outbox = NotificationOutbox.pending("request-1", nextAttemptAt);

        assertThat(outbox.event().eventId()).isNotBlank();
        assertThat(outbox.event().requestId()).isEqualTo("request-1");
        assertThat(outbox.event().eventType()).isEqualTo(NotificationOutbox.NOTIFICATION_REQUESTED);
        assertThat(outbox.dispatch().state().status()).isEqualTo(NotificationOutboxStatus.PENDING);
        assertThat(outbox.dispatch().state().attemptCount()).isZero();
        assertThat(outbox.dispatch().schedule().nextAttemptAt()).isEqualTo(nextAttemptAt);
    }

    @Test
    void 발행_시도_횟수는_0보다_작을_수_없다() {
        assertThatThrownBy(() -> new NotificationOutboxState(NotificationOutboxStatus.PENDING, -1, null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("attemptCount는 0 이상이어야 합니다.");
    }
}
