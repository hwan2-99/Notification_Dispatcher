package com.example.infra.kafka;

import static org.mockito.Mockito.verify;

import com.example.domain.notification.event.NotificationEvent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class KafkaNotificationEventListenerTest {

    @Mock
    private KafkaNotificationProducer notificationProducer;

    @InjectMocks
    private KafkaNotificationEventListener eventListener;

    @Test
    void 트랜잭션_커밋_후_카프카_알림_이벤트를_발행한다() {
        NotificationEvent event = new NotificationEvent("order-1001-payment-completed");

        eventListener.handle(event);

        verify(notificationProducer).send(event);
    }
}
