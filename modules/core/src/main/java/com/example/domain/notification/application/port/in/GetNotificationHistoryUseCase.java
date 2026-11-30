package com.example.domain.notification.application.port.in;

import com.example.domain.notification.application.NotificationCursor;
import com.example.domain.notification.application.NotificationHistoryResult;

public interface GetNotificationHistoryUseCase {

    NotificationHistoryResult getHistory(String requesterId, NotificationCursor cursor, int size);
}
