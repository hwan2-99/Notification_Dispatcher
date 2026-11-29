package com.example.domain.notification.application.port.out;

import java.time.Duration;

public record NotificationSendResult(
        Outcome outcome,
        Integer externalStatusCode,
        String errorMessage,
        Duration retryAfter
) {

    private static final int MAX_ERROR_LENGTH = 1_000;

    public NotificationSendResult {
        if (outcome == null) {
            throw new NullPointerException("outcome은 필수입니다.");
        }
        if (outcome != Outcome.SUCCESS && (errorMessage == null || errorMessage.isBlank())) {
            throw new IllegalArgumentException("실패 결과에는 errorMessage가 필요합니다.");
        }
        if (errorMessage != null && errorMessage.length() > MAX_ERROR_LENGTH) {
            errorMessage = errorMessage.substring(0, MAX_ERROR_LENGTH);
        }
        if (retryAfter != null && outcome != Outcome.RETRYABLE_FAILURE) {
            throw new IllegalArgumentException("retryAfter는 재시도 가능한 실패에만 사용할 수 있습니다.");
        }
        if (retryAfter != null && (retryAfter.isZero() || retryAfter.isNegative())) {
            throw new IllegalArgumentException("retryAfter는 0보다 커야 합니다.");
        }
    }

    public static NotificationSendResult success(int externalStatusCode) {
        return new NotificationSendResult(Outcome.SUCCESS, externalStatusCode, null, null);
    }

    public static NotificationSendResult retryableFailure(Integer externalStatusCode, String errorMessage) {
        return retryableFailure(externalStatusCode, errorMessage, null);
    }

    public static NotificationSendResult retryableFailure(Integer externalStatusCode, String errorMessage, Duration retryAfter) {
        return new NotificationSendResult(Outcome.RETRYABLE_FAILURE, externalStatusCode, errorMessage, retryAfter);
    }

    public static NotificationSendResult permanentFailure(Integer externalStatusCode, String errorMessage) {
        return new NotificationSendResult(Outcome.PERMANENT_FAILURE, externalStatusCode, errorMessage, null);
    }

    public static NotificationSendResult deliveryUnknown(String errorMessage) {
        return deliveryUnknown(null, errorMessage);
    }

    public static NotificationSendResult deliveryUnknown(Integer externalStatusCode, String errorMessage) {
        return new NotificationSendResult(Outcome.DELIVERY_UNKNOWN, externalStatusCode, errorMessage, null);
    }

    public boolean isSuccess() {
        return outcome == Outcome.SUCCESS;
    }

    public boolean isRetryable() {
        return outcome == Outcome.RETRYABLE_FAILURE;
    }

    public boolean isDeliveryUnknown() {
        return outcome == Outcome.DELIVERY_UNKNOWN;
    }

    public enum Outcome {
        SUCCESS,
        RETRYABLE_FAILURE,
        PERMANENT_FAILURE,
        DELIVERY_UNKNOWN
    }
}
