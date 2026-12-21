package com.example.global.exception;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum ErrorCode {

    INVALID_REQUEST("COMMON_001", "잘못된 요청입니다."),
    INTERNAL_SERVER_ERROR("COMMON_002", "서버 내부 오류가 발생했습니다."),
    NOTIFICATION_NOT_FOUND("NOTIFICATION_001", "알림을 찾을 수 없습니다."),
    DUPLICATE_NOTIFICATION("NOTIFICATION_002", "이미 처리 중인 알림 요청입니다."),
    IDEMPOTENCY_KEY_CONFLICT("NOTIFICATION_003", "동일한 requestId에 다른 요청 내용이 사용되었습니다."),
    NOTIFICATION_NOT_RETRYABLE("NOTIFICATION_004", "DEAD 상태의 알림만 수동 재처리할 수 있습니다."),
    FAILURE_ANALYSIS_NOT_FOUND("NOTIFICATION_005", "알림 실패 분석 결과를 찾을 수 없습니다.");

    private final String code;
    private final String message;
}
