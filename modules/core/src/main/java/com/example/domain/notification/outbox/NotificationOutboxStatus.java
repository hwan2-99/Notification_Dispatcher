package com.example.domain.notification.outbox;

public enum NotificationOutboxStatus {
    PENDING,
    PROCESSING,
    RETRY_WAIT,
    PUBLISHED,
    DEAD
}
