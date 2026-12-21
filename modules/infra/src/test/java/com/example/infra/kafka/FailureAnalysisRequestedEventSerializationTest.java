package com.example.infra.kafka;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.domain.notification.entity.NotificationChannel;
import com.example.domain.notification.entity.NotificationStatus;
import com.example.domain.notification.event.FailureAnalysisRequestedEvent;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.kafka.support.serializer.JsonSerializer;

class FailureAnalysisRequestedEventSerializationTest {

    @Test
    void ISO_8601_발생시각을_포함한_분석_요청을_JSON으로_직렬화한다() {
        FailureAnalysisRequestedEvent event = new FailureAnalysisRequestedEvent(
                "analysis-1",
                "request-1",
                NotificationStatus.DELIVERY_UNKNOWN,
                NotificationChannel.EMAIL,
                "Mock API HTTP 504",
                504,
                0,
                "2026-12-21T10:30:00"
        );

        byte[] serialized = new JsonSerializer<FailureAnalysisRequestedEvent>().serialize("topic", event);
        String json = new String(serialized, StandardCharsets.UTF_8);

        assertThat(json).contains("\"occurredAt\":\"2026-12-21T10:30:00\"");
    }
}
