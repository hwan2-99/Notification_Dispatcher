package com.example.infra.kafka;

import static org.mockito.Mockito.verify;

import com.example.domain.notification.application.port.in.SendNotificationUseCase;
import com.example.domain.notification.event.NotificationEvent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class KafkaNotificationConsumerTest {

    @Mock
    private SendNotificationUseCase sendNotificationUseCase;

    @InjectMocks
    private KafkaNotificationConsumer notificationConsumer;

    @Test
    void 카프카_알림_이벤트를_수신하면_알림_서비스에_위임한다() {
        NotificationEvent event = new NotificationEvent("order-1001-payment-completed");

        notificationConsumer.consume(event);

        verify(sendNotificationUseCase).send(event);
    }

    @Test
    void 재시도를_소진한_알림을_DLT에서_처리할_수_있다() {
        NotificationEvent event = new NotificationEvent("order-1001-payment-completed");

        notificationConsumer.handleDlt(event);
    }
}
