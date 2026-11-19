package com.example.infra.outbox;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.ArgumentMatchers.anyList;

import com.example.domain.notification.application.NotificationOutboxService;
import com.example.domain.notification.event.NotificationEvent;
import com.example.domain.notification.outbox.NotificationOutbox;
import com.example.domain.notification.outbox.NotificationOutboxDispatch;
import com.example.domain.notification.outbox.NotificationOutboxEvent;
import com.example.domain.notification.outbox.NotificationOutboxSchedule;
import com.example.domain.notification.outbox.NotificationOutboxState;
import com.example.domain.notification.outbox.NotificationOutboxStatus;
import com.example.infra.config.NotificationOutboxProperties;
import com.example.infra.kafka.KafkaNotificationProducer;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.support.SendResult;

@ExtendWith(MockitoExtension.class)
class NotificationOutboxDispatcherTest {

    @Mock
    private NotificationOutboxService outboxService;

    @Mock
    private KafkaNotificationProducer notificationProducer;

    @Mock
    private SendResult<String, NotificationEvent> sendResult;

    private NotificationOutboxDispatcher dispatcher;
    private NotificationOutboxProperties properties;

    @BeforeEach
    void setUp() {
        properties = new NotificationOutboxProperties(Duration.ofSeconds(30), Duration.ofSeconds(5), Duration.ofSeconds(5), 100, 3);
        dispatcher = new NotificationOutboxDispatcher(outboxService, notificationProducer, properties);
    }

    @Test
    void 선점한_Outbox의_Kafka_발행이_성공하면_발행_완료를_기록한다() {
        NotificationOutbox outbox = processingOutbox(1);
        when(outboxService.claimDispatchable(properties.processingTimeout(), properties.batchSize())).thenReturn(List.of(outbox));
        when(notificationProducer.send(new NotificationEvent(outbox.event().requestId()))).thenReturn(CompletableFuture.completedFuture(sendResult));
        when(outboxService.markPublished(List.of(outbox))).thenReturn(1);

        dispatcher.dispatch();

        verify(outboxService).markPublished(List.of(outbox));
    }

    @Test
    void Kafka_발행이_실패하면_Outbox에_재시도_정보를_기록한다() {
        NotificationOutbox outbox = processingOutbox(1);
        when(outboxService.claimDispatchable(properties.processingTimeout(), properties.batchSize())).thenReturn(List.of(outbox));
        when(notificationProducer.send(new NotificationEvent(outbox.event().requestId())))
                .thenReturn(CompletableFuture.failedFuture(new IllegalStateException("broker unavailable")));
        when(outboxService.markPublished(anyList())).thenReturn(0);
        when(outboxService.markFailed(outbox, "broker unavailable", properties.retryDelay(), properties.maxAttempts())).thenReturn(true);

        dispatcher.dispatch();

        verify(outboxService).markFailed(outbox, "broker unavailable", properties.retryDelay(), properties.maxAttempts());
    }

    @Test
    void Kafka_발행_요청이_즉시_실패해도_Outbox에_재시도_정보를_기록한다() {
        NotificationOutbox outbox = processingOutbox(1);
        when(outboxService.claimDispatchable(properties.processingTimeout(), properties.batchSize())).thenReturn(List.of(outbox));
        when(notificationProducer.send(new NotificationEvent(outbox.event().requestId())))
                .thenThrow(new IllegalStateException("serialization failed"));
        when(outboxService.markPublished(anyList())).thenReturn(0);
        when(outboxService.markFailed(outbox, "serialization failed", properties.retryDelay(), properties.maxAttempts())).thenReturn(true);

        dispatcher.dispatch();

        verify(outboxService).markFailed(outbox, "serialization failed", properties.retryDelay(), properties.maxAttempts());
    }

    private NotificationOutbox processingOutbox(int attemptCount) {
        return new NotificationOutbox(
                1L,
                new NotificationOutboxEvent("event-1", "request-1", NotificationOutbox.NOTIFICATION_REQUESTED),
                new NotificationOutboxDispatch(
                        new NotificationOutboxState(NotificationOutboxStatus.PROCESSING, attemptCount, null),
                        new NotificationOutboxSchedule(null, null, LocalDateTime.of(2026, 11, 17, 12, 0))
                )
        );
    }
}
