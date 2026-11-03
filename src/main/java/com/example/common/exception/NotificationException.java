package com.example.common.exception;

import java.util.Objects;
import lombok.Getter;

@Getter
public class NotificationException extends RuntimeException {

    private final ErrorCode errorCode;

    public NotificationException(ErrorCode errorCode) {
        super(Objects.requireNonNull(errorCode, "errorCode는 필수입니다.").getMessage());
        this.errorCode = errorCode;
    }
}
