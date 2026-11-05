package com.example.infra.kafka;

import com.example.domain.notification.event.NotificationEvent;
import com.example.infra.config.KafkaConfig;
import lombok.RequiredArgsConstructor;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class KafkaNotificationProducer {

    private final KafkaTemplate<String, NotificationEvent> kafkaTemplate;

    public void send(NotificationEvent event) {
        kafkaTemplate.send(KafkaConfig.NOTIFICATION_REQUESTED_TOPIC, event.requestId(), event);
    }
}
