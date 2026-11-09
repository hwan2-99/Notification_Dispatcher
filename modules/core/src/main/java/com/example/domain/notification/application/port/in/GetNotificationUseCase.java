package com.example.domain.notification.application.port.in;

import com.example.domain.notification.application.NotificationResult;

public interface GetNotificationUseCase {

    NotificationResult getByRequestId(String requestId);
}
