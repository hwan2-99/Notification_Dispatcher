package com.example.infra.notification;

import com.example.domain.notification.application.port.out.NotificationSender;
import com.example.domain.notification.entity.Notification;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class LoggingNotificationSender implements NotificationSender {

    @Override
    public void send(Notification notification) {
        log.info("[MOCK NOTIFICATION SENT] requestId={}, recipient={}, channel={}, content={}", notification.getRequestId(), notification.getRecipient(), notification.getChannel(), notification.getContent());
    }
}
