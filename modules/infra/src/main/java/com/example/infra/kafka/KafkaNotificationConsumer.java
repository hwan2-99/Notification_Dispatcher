package com.example.infra.kafka;

import com.example.domain.notification.application.port.in.SendNotificationUseCase;
import com.example.domain.notification.event.NotificationEvent;
import com.example.infra.config.KafkaConfig;
import lombok.RequiredArgsConstructor;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class KafkaNotificationConsumer {

    private final SendNotificationUseCase sendNotificationUseCase;

    @KafkaListener(topics = KafkaConfig.NOTIFICATION_REQUESTED_TOPIC)
    public void consume(NotificationEvent event) {
        sendNotificationUseCase.send(event);
    }
}
