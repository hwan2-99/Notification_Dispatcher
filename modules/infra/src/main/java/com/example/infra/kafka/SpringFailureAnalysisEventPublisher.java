package com.example.infra.kafka;

import com.example.domain.notification.application.port.out.FailureAnalysisEventPublisher;
import com.example.domain.notification.event.FailureAnalysisRequestedEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class SpringFailureAnalysisEventPublisher implements FailureAnalysisEventPublisher {

    private final ApplicationEventPublisher applicationEventPublisher;

    @Override
    public void publish(FailureAnalysisRequestedEvent event) {
        applicationEventPublisher.publishEvent(event);
    }
}
