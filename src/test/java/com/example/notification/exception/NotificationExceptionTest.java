package com.example.notification.exception;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.common.exception.ErrorCode;
import org.junit.jupiter.api.Test;

class NotificationExceptionTest {

    @Test
    void 에러_코드로_알림_예외를_생성할_수_있다() {
        NotificationException exception = new NotificationException(ErrorCode.NOTIFICATION_NOT_FOUND);

        assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.NOTIFICATION_NOT_FOUND);
        assertThat(exception.getMessage()).isEqualTo("알림을 찾을 수 없습니다.");
    }
}
