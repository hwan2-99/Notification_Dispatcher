package com.example.domain.notification.application;

import com.example.domain.notification.entity.NotificationStatus;
import java.util.Objects;

public enum DeliveryResult {
    PENDING,
    SUCCESS,
    FAILURE,
    UNKNOWN;

    public static DeliveryResult from(NotificationStatus status) {
        Objects.requireNonNull(status, "status는 필수입니다.");
        return switch (status) {
            case PENDING, PROCESSING, RETRY_WAIT -> PENDING;
            case SENT -> SUCCESS;
            case FAILED, DEAD -> FAILURE;
            case DELIVERY_UNKNOWN -> UNKNOWN;
        };
    }
}
