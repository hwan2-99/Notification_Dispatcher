package com.example.domain.notification.service;

import static org.mockito.Mockito.verify;

import com.example.global.config.KafkaConfig;
import com.example.domain.notification.dto.event.NotificationEvent;
import com.example.domain.notification.entity.NotificationChannel;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.core.KafkaTemplate;

@ExtendWith(MockitoExtension.class)
class KafkaNotificationProducerTest {

    @Mock
    private KafkaTemplate<String, NotificationEvent> kafkaTemplate;

    @InjectMocks
    private KafkaNotificationProducer notificationProducer;

    @Test
    void 요청_아이디를_키로_알림_이벤트를_발행한다() {
        NotificationEvent event = new NotificationEvent("order-1001-payment-completed", "user@example.com", NotificationChannel.EMAIL, "결제 완료", "주문 결제가 완료되었습니다.", LocalDateTime.of(2026, 11, 2, 12, 0));

        notificationProducer.send(event);

        verify(kafkaTemplate).send(KafkaConfig.NOTIFICATION_REQUESTED_TOPIC, event.requestId(), event);
    }
}
