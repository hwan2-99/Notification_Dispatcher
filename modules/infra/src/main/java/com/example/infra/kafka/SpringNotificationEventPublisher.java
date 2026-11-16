package com.example.infra.kafka;

import com.example.domain.notification.application.port.out.NotificationEventPublisher;
import com.example.domain.notification.event.NotificationEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class SpringNotificationEventPublisher implements NotificationEventPublisher {

    private final ApplicationEventPublisher applicationEventPublisher;

    @Override
    public void publish(NotificationEvent event) {
        applicationEventPublisher.publishEvent(event);
    }
}
