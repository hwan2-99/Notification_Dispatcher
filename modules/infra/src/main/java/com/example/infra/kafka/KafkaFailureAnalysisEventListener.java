package com.example.infra.kafka;

import com.example.domain.notification.event.FailureAnalysisRequestedEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
@RequiredArgsConstructor
public class KafkaFailureAnalysisEventListener {

    private final KafkaFailureAnalysisProducer failureAnalysisProducer;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void handle(FailureAnalysisRequestedEvent event) {
        failureAnalysisProducer.send(event);
    }
}
