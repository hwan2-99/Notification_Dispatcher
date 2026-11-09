package com.example.infra.kafka;

import com.example.domain.notification.event.NotificationEvent;
import com.example.infra.config.KafkaConfig;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class KafkaNotificationProducer {

    private final KafkaTemplate<String, NotificationEvent> kafkaTemplate;

    public void send(NotificationEvent event) {
        String topic = KafkaConfig.NOTIFICATION_REQUESTED_TOPIC;

        try {
            kafkaTemplate.send(topic, event.requestId(), event)
                    .whenComplete((result, exception) -> {
                        if (exception != null) {
                            log.error("Kafka 알림 이벤트 발행 실패. requestId={}, topic={}", event.requestId(), topic, exception);
                            return;
                        }

                        log.info("Kafka 알림 이벤트 발행 성공. requestId={}, topic={}, partition={}, offset={}", event.requestId(), topic, result.getRecordMetadata().partition(), result.getRecordMetadata().offset());
                    });
        } catch (RuntimeException exception) {
            log.error("Kafka 알림 이벤트 발행 요청 실패. requestId={}, topic={}", event.requestId(), topic, exception);
            throw exception;
        }
    }
}
