package com.example.domain.notification.application.port.in;

import com.example.domain.notification.application.NotificationResult;

public interface RetryDeadNotificationUseCase {

    NotificationResult retryDeadNotification(String requestId);
}
