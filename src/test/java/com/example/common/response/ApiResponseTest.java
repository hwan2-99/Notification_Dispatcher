package com.example.common.response;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ApiResponseTest {

    @Test
    void 데이터를_포함한_성공_응답을_생성할_수_있다() {
        TestData data = new TestData(1L, "알림");

        ApiResponse<TestData> response = ApiResponse.success(data);

        assertThat(response.isSuccess()).isTrue();
        assertThat(response.getMessage()).isEqualTo("요청이 성공적으로 처리되었습니다.");
        assertThat(response.getData()).isEqualTo(data);
    }

    @Test
    void 데이터가_없는_성공_응답을_생성할_수_있다() {
        ApiResponse<Void> response = ApiResponse.success();

        assertThat(response.isSuccess()).isTrue();
        assertThat(response.getData()).isNull();
    }

    @Test
    void 원하는_메시지로_성공_응답을_생성할_수_있다() {
        ApiResponse<String> response = ApiResponse.success("알림이 접수되었습니다.", "request-id");

        assertThat(response.isSuccess()).isTrue();
        assertThat(response.getMessage()).isEqualTo("알림이 접수되었습니다.");
        assertThat(response.getData()).isEqualTo("request-id");
    }

    @Test
    void 실패_응답을_생성할_수_있다() {
        ApiResponse<Void> response = ApiResponse.failure("요청을 처리할 수 없습니다.");

        assertThat(response.isSuccess()).isFalse();
        assertThat(response.getMessage()).isEqualTo("요청을 처리할 수 없습니다.");
        assertThat(response.getData()).isNull();
    }

    private record TestData(Long id, String name) {
    }
}
