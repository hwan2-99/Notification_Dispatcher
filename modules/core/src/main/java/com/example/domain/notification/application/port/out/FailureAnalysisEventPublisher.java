package com.example.domain.notification.application.port.out;

import com.example.domain.notification.event.FailureAnalysisRequestedEvent;

public interface FailureAnalysisEventPublisher {

    void publish(FailureAnalysisRequestedEvent event);
}
