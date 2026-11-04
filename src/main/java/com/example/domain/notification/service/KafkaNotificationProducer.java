package com.example.domain.notification.service;

import com.example.global.config.KafkaConfig;
import com.example.domain.notification.dto.event.NotificationEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class KafkaNotificationProducer implements NotificationProducer {

    private final KafkaTemplate<String, NotificationEvent> kafkaTemplate;

    @Override
    public void send(NotificationEvent event) {
        kafkaTemplate.send(KafkaConfig.NOTIFICATION_REQUESTED_TOPIC, event.requestId(), event);
    }
}
