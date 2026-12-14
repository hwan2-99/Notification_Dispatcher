package com.example.infra.kafka;

import com.example.domain.notification.application.port.in.SendNotificationUseCase;
import com.example.domain.notification.application.NotificationRetryableException;
import com.example.domain.notification.event.NotificationEvent;
import com.example.infra.config.KafkaConfig;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.BackOff;
import org.springframework.kafka.annotation.DltHandler;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.annotation.RetryableTopic;
import org.springframework.kafka.retrytopic.DltStrategy;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@ConditionalOnProperty(prefix = "notification.worker", name = "enabled", havingValue = "true", matchIfMissing = true)
@RequiredArgsConstructor
public class KafkaNotificationConsumer {

    private final SendNotificationUseCase sendNotificationUseCase;

    @RetryableTopic(
            attempts = "${notification.kafka-retry.attempts:4}",
            backOff = @BackOff(
                    delayString = "${notification.kafka-retry.delay-ms:1000}",
                    multiplierString = "${notification.kafka-retry.multiplier:5}",
                    maxDelayString = "${notification.kafka-retry.max-delay-ms:15000}"
            ),
            include = NotificationRetryableException.class,
            retryTopicSuffix = ".retry",
            dltTopicSuffix = ".dlt",
            dltStrategy = DltStrategy.FAIL_ON_ERROR,
            numPartitions = "${notification.kafka.partitions:3}",
            replicationFactor = "1"
    )
    @KafkaListener(topics = KafkaConfig.NOTIFICATION_REQUESTED_TOPIC)
    public void consume(NotificationEvent event) {
        sendNotificationUseCase.send(event);
    }

    @DltHandler
    public void handleDlt(NotificationEvent event) {
        log.error("알림 발송 재시도 소진으로 DLT 이동. requestId={}", event.requestId());
    }
}
