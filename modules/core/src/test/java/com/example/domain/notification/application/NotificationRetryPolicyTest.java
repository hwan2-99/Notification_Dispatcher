package com.example.domain.notification.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;

class NotificationRetryPolicyTest {

    private final NotificationRetryPolicy retryPolicy = new NotificationRetryPolicy(3, List.of(Duration.ofSeconds(1), Duration.ofSeconds(5), Duration.ofSeconds(15)));
    private final LocalDateTime attemptedAt = LocalDateTime.of(2026, 11, 16, 12, 0);

    @Test
    void 실패_횟수에_따라_재시도_대기_시간을_증가시킨다() {
        assertThat(retryPolicy.nextRetryAt(0, attemptedAt)).isEqualTo(attemptedAt.plusSeconds(1));
        assertThat(retryPolicy.nextRetryAt(1, attemptedAt)).isEqualTo(attemptedAt.plusSeconds(5));
        assertThat(retryPolicy.nextRetryAt(2, attemptedAt)).isEqualTo(attemptedAt.plusSeconds(15));
    }

    @Test
    void 외부_API가_지정한_재시도_대기시간을_기본_Backoff보다_우선한다() {
        assertThat(retryPolicy.nextRetryAt(0, attemptedAt, Duration.ofSeconds(30)))
                .isEqualTo(attemptedAt.plusSeconds(30));
    }

    @Test
    void 세_번의_재시도를_모두_사용하면_재시도할_수_없다() {
        assertThat(retryPolicy.isExhausted(3)).isTrue();
        assertThatThrownBy(() -> retryPolicy.nextRetryAt(3, attemptedAt))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("최대 재시도 횟수를 초과했습니다.");
    }
}
