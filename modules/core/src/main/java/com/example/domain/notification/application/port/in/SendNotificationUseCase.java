package com.example.domain.notification.application.port.in;

import com.example.domain.notification.event.NotificationEvent;

public interface SendNotificationUseCase {

    void send(NotificationEvent event);
}
