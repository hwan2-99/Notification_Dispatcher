package com.example.infra.kafka;

import com.example.domain.notification.application.port.in.RecordFailureAnalysisUseCase;
import com.example.domain.notification.analysis.FailureAnalysisCategory;
import com.example.domain.notification.analysis.FailureAnalysisMode;
import com.example.domain.notification.analysis.FailureAnalysisSeverity;
import com.example.domain.notification.entity.NotificationStatus;
import com.example.domain.notification.event.FailureAnalysisCompletedEvent;
import com.example.infra.config.KafkaConfig;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class KafkaFailureAnalysisResultConsumer {

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final RecordFailureAnalysisUseCase recordFailureAnalysisUseCase;

    @KafkaListener(
            topics = KafkaConfig.FAILURE_ANALYSIS_COMPLETED_TOPIC,
            groupId = "notification-failure-analysis-results",
            containerFactory = "analysisResultKafkaListenerContainerFactory"
    )
    public void consume(String payload) {
        try {
            FailureAnalysisCompletedPayload completedPayload = objectMapper.readValue(payload, FailureAnalysisCompletedPayload.class);
            FailureAnalysisCompletedEvent event = completedPayload.toEvent();
            recordFailureAnalysisUseCase.record(event.toAnalysis());
            log.info(
                    "실패 분석 결과 저장 완료. analysisId={}, requestId={}, category={}, mode={}",
                    event.analysisId(),
                    event.requestId(),
                    event.category(),
                    event.mode()
            );
        } catch (JsonProcessingException exception) {
            throw new IllegalArgumentException("실패 분석 결과 JSON을 읽을 수 없습니다.", exception);
        }
    }

    private record FailureAnalysisCompletedPayload(
            String analysisId,
            String requestId,
            NotificationStatus notificationStatus,
            FailureAnalysisCategory category,
            FailureAnalysisSeverity severity,
            String summary,
            String recommendedAction,
            List<String> runbookReferences,
            FailureAnalysisMode mode,
            String model,
            String analyzedAt
    ) {

        private FailureAnalysisCompletedEvent toEvent() {
            return new FailureAnalysisCompletedEvent(
                    analysisId,
                    requestId,
                    notificationStatus,
                    category,
                    severity,
                    summary,
                    recommendedAction,
                    runbookReferences,
                    mode,
                    model,
                    Instant.parse(analyzedAt)
            );
        }
    }
}
