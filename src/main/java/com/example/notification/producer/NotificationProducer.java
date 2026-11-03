package com.example.notification.producer;

import com.example.notification.event.NotificationEvent;

public interface NotificationProducer {

    void send(NotificationEvent event);
}
