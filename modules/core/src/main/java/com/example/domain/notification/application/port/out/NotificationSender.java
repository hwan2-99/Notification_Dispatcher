package com.example.domain.notification.application.port.out;

import com.example.domain.notification.entity.Notification;

public interface NotificationSender {

    void send(Notification notification);
}
