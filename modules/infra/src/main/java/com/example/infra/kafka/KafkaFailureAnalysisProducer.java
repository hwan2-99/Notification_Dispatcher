package com.example.infra.kafka;

import com.example.domain.notification.event.FailureAnalysisRequestedEvent;
import com.example.infra.config.KafkaConfig;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class KafkaFailureAnalysisProducer {

    private final KafkaTemplate<String, FailureAnalysisRequestedEvent> kafkaTemplate;

    public void send(FailureAnalysisRequestedEvent event) {
        kafkaTemplate.send(KafkaConfig.FAILURE_ANALYSIS_REQUESTED_TOPIC, event.requestId(), event)
                .whenComplete((result, exception) -> {
                    if (exception != null) {
                        log.error(
                                "실패 분석 이벤트 발행 실패. analysisId={}, requestId={}",
                                event.analysisId(),
                                event.requestId(),
                                exception
                        );
                        return;
                    }
                    log.debug(
                            "실패 분석 이벤트 발행 성공. analysisId={}, requestId={}, partition={}, offset={}",
                            event.analysisId(),
                            event.requestId(),
                            result.getRecordMetadata().partition(),
                            result.getRecordMetadata().offset()
                    );
                });
    }
}
