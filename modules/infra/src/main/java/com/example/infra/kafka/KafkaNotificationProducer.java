package com.example.infra.kafka;

import com.example.domain.notification.event.NotificationEvent;
import com.example.infra.config.KafkaConfig;
import java.util.concurrent.CompletableFuture;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class KafkaNotificationProducer {

    private final KafkaTemplate<String, NotificationEvent> kafkaTemplate;

    public CompletableFuture<SendResult<String, NotificationEvent>> send(NotificationEvent event) {
        String topic = KafkaConfig.NOTIFICATION_REQUESTED_TOPIC;

        try {
            CompletableFuture<SendResult<String, NotificationEvent>> future = kafkaTemplate.send(topic, event.requestId(), event);
            future.whenComplete((result, exception) -> {
                if (exception != null) {
                    log.error("Kafka 알림 이벤트 발행 실패. requestId={}, topic={}", event.requestId(), topic, exception);
                    return;
                }

                log.debug("Kafka 알림 이벤트 발행 성공. requestId={}, topic={}, partition={}, offset={}", event.requestId(), topic, result.getRecordMetadata().partition(), result.getRecordMetadata().offset());
            });
            return future;
        } catch (RuntimeException exception) {
            log.error("Kafka 알림 이벤트 발행 요청 실패. requestId={}, topic={}", event.requestId(), topic, exception);
            throw exception;
        }
    }
}
