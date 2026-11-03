package com.example.notification.event;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.notification.domain.Notification;
import com.example.notification.domain.NotificationChannel;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;

class NotificationEventTest {

    @Test
    void 알림_도메인을_카프카_이벤트로_변환할_수_있다() {
        LocalDateTime requestedAt = LocalDateTime.of(2026, 11, 2, 12, 0);
        Notification notification = Notification.create("order-1001-payment-completed", "user@example.com", NotificationChannel.EMAIL, "결제 완료", "주문 결제가 완료되었습니다.", requestedAt);

        NotificationEvent event = NotificationEvent.from(notification);

        assertThat(event.requestId()).isEqualTo("order-1001-payment-completed");
        assertThat(event.recipient()).isEqualTo("user@example.com");
        assertThat(event.channel()).isEqualTo(NotificationChannel.EMAIL);
        assertThat(event.title()).isEqualTo("결제 완료");
        assertThat(event.content()).isEqualTo("주문 결제가 완료되었습니다.");
        assertThat(event.requestedAt()).isEqualTo(requestedAt);
    }
}
