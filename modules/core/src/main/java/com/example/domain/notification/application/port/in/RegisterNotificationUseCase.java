package com.example.domain.notification.application.port.in;

import com.example.domain.notification.application.NotificationResult;
import com.example.domain.notification.application.RegisterNotificationCommand;

public interface RegisterNotificationUseCase {

    NotificationResult register(RegisterNotificationCommand command);
}
