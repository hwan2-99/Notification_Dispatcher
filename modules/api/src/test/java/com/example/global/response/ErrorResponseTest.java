package com.example.global.response;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.global.exception.ErrorCode;
import org.junit.jupiter.api.Test;

class ErrorResponseTest {

    @Test
    void 에러_코드로_실패_응답을_생성할_수_있다() {
        ErrorResponse response = ErrorResponse.from(ErrorCode.NOTIFICATION_NOT_FOUND);

        assertThat(response.isSuccess()).isFalse();
        assertThat(response.getCode()).isEqualTo("NOTIFICATION_001");
        assertThat(response.getMessage()).isEqualTo("알림을 찾을 수 없습니다.");
    }

    @Test
    void 에러_메시지를_변경해_실패_응답을_생성할_수_있다() {
        ErrorResponse response = ErrorResponse.of(ErrorCode.INVALID_REQUEST, "recipient는 필수입니다.");

        assertThat(response.getCode()).isEqualTo("COMMON_001");
        assertThat(response.getMessage()).isEqualTo("recipient는 필수입니다.");
    }
}
