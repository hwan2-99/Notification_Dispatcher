package com.example.domain.notification.application.port.in;

import com.example.domain.notification.application.NotificationCursor;
import com.example.domain.notification.application.DeliveryResult;
import com.example.domain.notification.application.NotificationHistoryResult;

public interface GetNotificationHistoryUseCase {

    NotificationHistoryResult getHistory(String requesterId, DeliveryResult deliveryResult, NotificationCursor cursor, int size);
}
