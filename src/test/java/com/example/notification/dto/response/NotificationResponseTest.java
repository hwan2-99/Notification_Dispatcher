package com.example.notification.dto.response;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.notification.domain.Notification;
import com.example.notification.domain.NotificationChannel;
import com.example.notification.domain.NotificationStatus;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;

class NotificationResponseTest {

    @Test
    void 알림_도메인을_응답으로_변환할_수_있다() {
        LocalDateTime requestedAt = LocalDateTime.of(2026, 11, 2, 12, 0);
        Notification notification = Notification.create("order-1001-payment-completed", "user@example.com", NotificationChannel.EMAIL, "결제 완료", "주문 결제가 완료되었습니다.", requestedAt);

        NotificationResponse response = NotificationResponse.from(notification);

        assertThat(response.id()).isNull();
        assertThat(response.requestId()).isEqualTo("order-1001-payment-completed");
        assertThat(response.recipient()).isEqualTo("user@example.com");
        assertThat(response.channel()).isEqualTo(NotificationChannel.EMAIL);
        assertThat(response.title()).isEqualTo("결제 완료");
        assertThat(response.content()).isEqualTo("주문 결제가 완료되었습니다.");
        assertThat(response.status()).isEqualTo(NotificationStatus.PENDING);
        assertThat(response.requestedAt()).isEqualTo(requestedAt);
        assertThat(response.sentAt()).isNull();
    }
}
