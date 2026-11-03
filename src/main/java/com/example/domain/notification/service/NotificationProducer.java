package com.example.domain.notification.service;

import com.example.domain.notification.dto.event.NotificationEvent;

public interface NotificationProducer {

    void send(NotificationEvent event);
}
