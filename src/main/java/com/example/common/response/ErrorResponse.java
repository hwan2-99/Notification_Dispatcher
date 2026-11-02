package com.example.common.response;

import com.example.common.exception.ErrorCode;
import lombok.Getter;

@Getter
public class ErrorResponse {

    private final boolean success;
    private final String code;
    private final String message;

    private ErrorResponse(String code, String message) {
        this.success = false;
        this.code = code;
        this.message = message;
    }

    public static ErrorResponse from(ErrorCode errorCode) {
        return new ErrorResponse(errorCode.code(), errorCode.message());
    }

    public static ErrorResponse of(ErrorCode errorCode, String message) {
        return new ErrorResponse(errorCode.code(), message);
    }
}
