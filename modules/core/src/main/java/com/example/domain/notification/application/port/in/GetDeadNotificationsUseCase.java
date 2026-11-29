package com.example.domain.notification.application.port.in;

import com.example.domain.notification.application.NotificationPageResult;

public interface GetDeadNotificationsUseCase {

    NotificationPageResult getDeadNotifications(int page, int size);
}
