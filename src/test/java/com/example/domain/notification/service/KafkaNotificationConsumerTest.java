package com.example.domain.notification.service;

import static org.mockito.Mockito.verify;

import com.example.domain.notification.dto.event.NotificationEvent;
import com.example.domain.notification.entity.NotificationChannel;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class KafkaNotificationConsumerTest {

    @Mock
    private NotificationService notificationService;

    @InjectMocks
    private KafkaNotificationConsumer notificationConsumer;

    @Test
    void 카프카_알림_이벤트를_수신하면_알림_서비스에_위임한다() {
        NotificationEvent event = new NotificationEvent("order-1001-payment-completed", "user@example.com", NotificationChannel.EMAIL, "결제 완료", "주문 결제가 완료되었습니다.", LocalDateTime.of(2026, 11, 3, 11, 0));

        notificationConsumer.consume(event);

        verify(notificationService).send(event);
    }
}
