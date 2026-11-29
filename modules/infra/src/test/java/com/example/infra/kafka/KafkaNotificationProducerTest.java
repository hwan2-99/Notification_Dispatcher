package com.example.infra.kafka;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.domain.notification.event.NotificationEvent;
import com.example.infra.config.KafkaConfig;
import java.util.concurrent.CompletableFuture;
import org.apache.kafka.clients.producer.RecordMetadata;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;

@ExtendWith(MockitoExtension.class)
class KafkaNotificationProducerTest {

    @Mock
    private KafkaTemplate<String, NotificationEvent> kafkaTemplate;

    @Mock
    private SendResult<String, NotificationEvent> sendResult;

    @Mock
    private RecordMetadata recordMetadata;

    @InjectMocks
    private KafkaNotificationProducer notificationProducer;

    @Test
    void 요청_아이디를_키로_알림_이벤트를_발행한다() {
        NotificationEvent event = new NotificationEvent("order-1001-payment-completed");
        when(kafkaTemplate.send(KafkaConfig.NOTIFICATION_REQUESTED_TOPIC, event.requestId(), event)).thenReturn(CompletableFuture.completedFuture(sendResult));
        when(sendResult.getRecordMetadata()).thenReturn(recordMetadata);
        when(recordMetadata.partition()).thenReturn(1);
        when(recordMetadata.offset()).thenReturn(10L);

        CompletableFuture<SendResult<String, NotificationEvent>> result = notificationProducer.send(event);

        verify(kafkaTemplate).send(KafkaConfig.NOTIFICATION_REQUESTED_TOPIC, event.requestId(), event);
        assertThat(result).isCompletedWithValue(sendResult);
    }

    @Test
    void 카프카_비동기_발행에_실패해도_콜백에서_결과를_처리한다() {
        NotificationEvent event = new NotificationEvent("order-1001-payment-completed");
        CompletableFuture<SendResult<String, NotificationEvent>> failedFuture = CompletableFuture.failedFuture(new IllegalStateException("broker unavailable"));
        when(kafkaTemplate.send(KafkaConfig.NOTIFICATION_REQUESTED_TOPIC, event.requestId(), event)).thenReturn(failedFuture);

        assertThatCode(() -> notificationProducer.send(event)).doesNotThrowAnyException();

        verify(kafkaTemplate).send(KafkaConfig.NOTIFICATION_REQUESTED_TOPIC, event.requestId(), event);
    }

    @Test
    void 카프카_발행_요청이_즉시_실패하면_예외를_다시_던진다() {
        NotificationEvent event = new NotificationEvent("order-1001-payment-completed");
        IllegalStateException failure = new IllegalStateException("serialization failed");
        when(kafkaTemplate.send(KafkaConfig.NOTIFICATION_REQUESTED_TOPIC, event.requestId(), event)).thenThrow(failure);

        assertThatThrownBy(() -> notificationProducer.send(event)).isSameAs(failure);
    }
}
