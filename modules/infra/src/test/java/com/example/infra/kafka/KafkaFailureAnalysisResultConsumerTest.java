package com.example.infra.kafka;

import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.verify;

import com.example.domain.notification.application.port.in.RecordFailureAnalysisUseCase;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class KafkaFailureAnalysisResultConsumerTest {

    @Mock
    private RecordFailureAnalysisUseCase recordFailureAnalysisUseCase;

    @InjectMocks
    private KafkaFailureAnalysisResultConsumer consumer;

    @Test
    void 분석_완료_JSON을_도메인_결과로_저장한다() {
        consumer.consume("""
                {
                  "analysisId": "attempt-1",
                  "requestId": "request-1",
                  "notificationStatus": "DELIVERY_UNKNOWN",
                  "category": "DELIVERY_UNCERTAIN",
                  "severity": "HIGH",
                  "summary": "응답 유실 가능성이 있습니다.",
                  "recommendedAction": "제공자 처리 결과를 먼저 확인합니다.",
                  "runbookReferences": ["delivery-uncertain.md"],
                  "mode": "FALLBACK",
                  "model": null,
                  "analyzedAt": "2026-12-21T10:00:00Z"
                }
                """);

        verify(recordFailureAnalysisUseCase).record(argThat(analysis ->
                analysis.analysisId().equals("attempt-1")
                        && analysis.requestId().equals("request-1")
                        && analysis.runbookReferences().contains("delivery-uncertain.md")
        ));
    }
}
