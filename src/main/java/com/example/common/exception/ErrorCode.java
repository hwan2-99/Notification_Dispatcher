package com.example.common.exception;

import java.util.Objects;
import org.springframework.http.HttpStatus;

public record ErrorCode(HttpStatus status, String code, String message) {

    public static final ErrorCode INVALID_REQUEST = new ErrorCode(HttpStatus.BAD_REQUEST, "COMMON_001", "잘못된 요청입니다.");
    public static final ErrorCode INTERNAL_SERVER_ERROR = new ErrorCode(HttpStatus.INTERNAL_SERVER_ERROR, "COMMON_002", "서버 내부 오류가 발생했습니다.");
    public static final ErrorCode NOTIFICATION_NOT_FOUND = new ErrorCode(HttpStatus.NOT_FOUND, "NOTIFICATION_001", "알림을 찾을 수 없습니다.");
    public static final ErrorCode DUPLICATE_NOTIFICATION = new ErrorCode(HttpStatus.CONFLICT, "NOTIFICATION_002", "이미 처리된 알림 요청입니다.");

    public ErrorCode {
        Objects.requireNonNull(status, "status는 필수입니다.");
        if (code == null || code.isBlank()) {
            throw new IllegalArgumentException("code는 필수입니다.");
        }
        if (message == null || message.isBlank()) {
            throw new IllegalArgumentException("message는 필수입니다.");
        }
    }
}
