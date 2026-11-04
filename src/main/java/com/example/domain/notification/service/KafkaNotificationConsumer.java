package com.example.domain.notification.service;

import com.example.global.config.KafkaConfig;
import com.example.domain.notification.dto.event.NotificationEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class KafkaNotificationConsumer {

    private final NotificationService notificationService;

    @KafkaListener(topics = KafkaConfig.NOTIFICATION_REQUESTED_TOPIC)
    public void consume(NotificationEvent event) {
        notificationService.send(event);
    }
}
