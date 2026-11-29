package com.example.global.exception;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.global.response.ErrorResponse;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void 비즈니스_예외을_에러_응답으로_변환할_수_있다() {
        BusinessException exception = new BusinessException(ErrorCode.NOTIFICATION_NOT_FOUND);

        ResponseEntity<ErrorResponse> response = handler.handleBusinessException(exception);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getCode()).isEqualTo("NOTIFICATION_001");
        assertThat(response.getBody().getMessage()).isEqualTo("알림을 찾을 수 없습니다.");
    }

    @Test
    void 잘못된_인자_예외를_잘못된_요청_응답으로_변환할_수_있다() {
        ResponseEntity<ErrorResponse> response = handler.handleIllegalArgumentException(new IllegalArgumentException("content는 필수입니다."));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getCode()).isEqualTo("COMMON_001");
        assertThat(response.getBody().getMessage()).isEqualTo("content는 필수입니다.");
    }

    @Test
    void 재처리할_수_없는_알림은_충돌_응답으로_변환한다() {
        ResponseEntity<ErrorResponse> response = handler.handleBusinessException(new BusinessException(ErrorCode.NOTIFICATION_NOT_RETRYABLE));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getCode()).isEqualTo("NOTIFICATION_004");
    }

    @Test
    void 예상하지_못한_예외의_내부_내용을_응답에_노출하지_않는다() {
        ResponseEntity<ErrorResponse> response = handler.handleException(new RuntimeException("민감한 내부 오류"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getCode()).isEqualTo("COMMON_002");
        assertThat(response.getBody().getMessage()).isEqualTo("서버 내부 오류가 발생했습니다.");
    }
}
