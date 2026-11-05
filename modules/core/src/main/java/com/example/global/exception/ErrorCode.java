package com.example.global.exception;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum ErrorCode {

    INVALID_REQUEST("COMMON_001", "잘못된 요청입니다."),
    INTERNAL_SERVER_ERROR("COMMON_002", "서버 내부 오류가 발생했습니다."),
    NOTIFICATION_NOT_FOUND("NOTIFICATION_001", "알림을 찾을 수 없습니다."),
    DUPLICATE_NOTIFICATION("NOTIFICATION_002", "이미 처리된 알림 요청입니다.");

    private final String code;
    private final String message;
}
