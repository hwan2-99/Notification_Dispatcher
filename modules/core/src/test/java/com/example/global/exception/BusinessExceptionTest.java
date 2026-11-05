package com.example.global.exception;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class BusinessExceptionTest {

    @Test
    void 에러_코드로_비즈니스_예외를_생성할_수_있다() {
        BusinessException exception = new BusinessException(ErrorCode.NOTIFICATION_NOT_FOUND);

        assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.NOTIFICATION_NOT_FOUND);
        assertThat(exception.getMessage()).isEqualTo("알림을 찾을 수 없습니다.");
    }
}
