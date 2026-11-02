package com.example.notification.dto.request;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.notification.domain.NotificationChannel;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import java.util.Set;
import org.junit.jupiter.api.Test;

class NotificationRequestTest {

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    void 유효한_알림_요청은_검증을_통과한다() {
        NotificationRequest request = new NotificationRequest("order-1001-payment-completed", "user@example.com", NotificationChannel.EMAIL, "결제 완료", "주문 결제가 완료되었습니다.");

        Set<ConstraintViolation<NotificationRequest>> violations = validator.validate(request);

        assertThat(violations).isEmpty();
    }

    @Test
    void 필수값이_없는_알림_요청은_검증에_실패한다() {
        NotificationRequest request = new NotificationRequest(null, " ", null, null, "");

        Set<ConstraintViolation<NotificationRequest>> violations = validator.validate(request);

        assertThat(violations)
                .extracting(violation -> violation.getPropertyPath().toString())
                .containsExactlyInAnyOrder("requestId", "recipient", "channel", "content");
    }
}
