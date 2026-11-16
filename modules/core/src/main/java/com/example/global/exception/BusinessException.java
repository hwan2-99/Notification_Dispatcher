package com.example.global.exception;

import java.util.Objects;
import lombok.Getter;

@Getter
public class BusinessException extends RuntimeException {

    private final ErrorCode errorCode;

    public BusinessException(ErrorCode errorCode) {
        super(Objects.requireNonNull(errorCode, "errorCode는 필수입니다.").getMessage());
        this.errorCode = errorCode;
    }
}
