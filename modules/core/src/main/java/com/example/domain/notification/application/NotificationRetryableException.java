package com.example.domain.notification.application;

public class NotificationRetryableException extends RuntimeException {

    private final String requestId;

    public NotificationRetryableException(String requestId, String message) {
        super(message);
        this.requestId = requestId;
    }

    public String getRequestId() {
        return requestId;
    }
}
