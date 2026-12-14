package com.example.domain.notification.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.domain.notification.entity.NotificationStatus;
import org.junit.jupiter.api.Test;

class DeliveryResultTest {

    @Test
    void 발송_결과를_내부_알림_상태_목록으로_변환한다() {
        assertThat(DeliveryResult.PENDING.statuses()).containsExactly(
                NotificationStatus.PENDING,
                NotificationStatus.PROCESSING,
                NotificationStatus.RETRY_WAIT
        );
        assertThat(DeliveryResult.SUCCESS.statuses()).containsExactly(NotificationStatus.SENT);
        assertThat(DeliveryResult.FAILURE.statuses()).containsExactly(
                NotificationStatus.FAILED,
                NotificationStatus.DEAD
        );
        assertThat(DeliveryResult.UNKNOWN.statuses()).containsExactly(NotificationStatus.DELIVERY_UNKNOWN);
    }
}
