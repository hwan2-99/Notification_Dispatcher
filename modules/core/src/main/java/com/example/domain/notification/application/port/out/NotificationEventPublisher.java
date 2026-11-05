package com.example.domain.notification.application.port.out;

import com.example.domain.notification.event.NotificationEvent;

public interface NotificationEventPublisher {

    void publish(NotificationEvent event);
}
