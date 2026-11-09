package com.example.infra.kafka;

import static org.mockito.Mockito.verify;

import com.example.domain.notification.event.NotificationEvent;
import com.example.infra.config.KafkaConfig;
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
        NotificationEvent event = new NotificationEvent("order-1001-payment-completed");

        notificationProducer.send(event);

        verify(kafkaTemplate).send(KafkaConfig.NOTIFICATION_REQUESTED_TOPIC, event.requestId(), event);
    }
}
