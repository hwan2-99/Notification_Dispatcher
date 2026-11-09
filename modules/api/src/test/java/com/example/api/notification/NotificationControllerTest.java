package com.example.api.notification;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.api.notification.dto.NotificationRequest;
import com.example.domain.notification.application.NotificationResult;
import com.example.domain.notification.application.RegisterNotificationCommand;
import com.example.domain.notification.application.port.in.GetNotificationUseCase;
import com.example.domain.notification.application.port.in.RegisterNotificationUseCase;
import com.example.domain.notification.entity.NotificationChannel;
import com.example.domain.notification.entity.NotificationStatus;
import com.example.global.exception.BusinessException;
import com.example.global.exception.ErrorCode;
import com.example.global.exception.GlobalExceptionHandler;
import java.time.LocalDateTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

@ExtendWith(MockitoExtension.class)
class NotificationControllerTest {

    @Mock
    private RegisterNotificationUseCase registerNotificationUseCase;

    @Mock
    private GetNotificationUseCase getNotificationUseCase;

    @InjectMocks
    private NotificationController notificationController;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(notificationController).setControllerAdvice(new GlobalExceptionHandler()).build();
    }

    @Test
    void 알림_발송_요청을_등록하면_승인_응답을_반환한다() throws Exception {
        NotificationResult result = new NotificationResult(1L, "order-1001-payment-completed", "user@example.com", NotificationChannel.EMAIL, "결제 완료", "주문 결제가 완료되었습니다.", NotificationStatus.PENDING, LocalDateTime.of(2026, 11, 2, 12, 0), null);
        when(registerNotificationUseCase.register(any(RegisterNotificationCommand.class))).thenReturn(result);

        mockMvc.perform(post("/notifications").contentType(MediaType.APPLICATION_JSON).content("{\"requestId\":\"order-1001-payment-completed\",\"recipient\":\"user@example.com\",\"channel\":\"EMAIL\",\"title\":\"결제 완료\",\"content\":\"주문 결제가 완료되었습니다.\"}"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("알림 발송 요청이 등록되었습니다."))
                .andExpect(jsonPath("$.data.requestId").value("order-1001-payment-completed"))
                .andExpect(jsonPath("$.data.status").value("PENDING"));
    }

    @Test
    void 필수값이_없는_알림_발송_요청은_거부한다() throws Exception {
        mockMvc.perform(post("/notifications").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("COMMON_001"));

        verifyNoInteractions(registerNotificationUseCase);
    }

    @Test
    void 요청_아이디로_접수된_알림을_조회할_수_있다() throws Exception {
        NotificationResult result = new NotificationResult(1L, "order-1001-payment-completed", "user@example.com", NotificationChannel.EMAIL, "결제 완료", "주문 결제가 완료되었습니다.", NotificationStatus.PENDING, LocalDateTime.of(2026, 11, 2, 12, 0), null);
        when(getNotificationUseCase.getByRequestId(result.requestId())).thenReturn(result);

        mockMvc.perform(get("/notifications/requests/{requestId}", result.requestId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.id").value(1L))
                .andExpect(jsonPath("$.data.requestId").value(result.requestId()))
                .andExpect(jsonPath("$.data.status").value("PENDING"));
    }

    @Test
    void 동일한_요청_아이디에_다른_내용을_등록하면_충돌_응답을_반환한다() throws Exception {
        when(registerNotificationUseCase.register(any(RegisterNotificationCommand.class))).thenThrow(new BusinessException(ErrorCode.IDEMPOTENCY_KEY_CONFLICT));

        mockMvc.perform(post("/notifications").contentType(MediaType.APPLICATION_JSON).content("{\"requestId\":\"order-1001-payment-completed\",\"recipient\":\"other@example.com\",\"channel\":\"EMAIL\",\"title\":\"결제 완료\",\"content\":\"다른 알림 내용입니다.\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("NOTIFICATION_003"))
                .andExpect(jsonPath("$.message").value("동일한 requestId에 다른 요청 내용이 사용되었습니다."));
    }

    @Test
    void 접수되지_않은_요청_아이디를_조회하면_찾을_수_없음_응답을_반환한다() throws Exception {
        when(getNotificationUseCase.getByRequestId("unknown-request")).thenThrow(new BusinessException(ErrorCode.NOTIFICATION_NOT_FOUND));

        mockMvc.perform(get("/notifications/requests/{requestId}", "unknown-request"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("NOTIFICATION_001"));
    }

    @Test
    void 지원하지_않는_알림_채널은_잘못된_요청으로_응답한다() throws Exception {
        mockMvc.perform(post("/notifications").contentType(MediaType.APPLICATION_JSON).content("{\"requestId\":\"order-1001-payment-completed\",\"recipient\":\"user@example.com\",\"channel\":\"UNKNOWN\",\"title\":\"결제 완료\",\"content\":\"주문 결제가 완료되었습니다.\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("COMMON_001"))
                .andExpect(jsonPath("$.message").value("잘못된 요청입니다."));

        verifyNoInteractions(registerNotificationUseCase);
    }

    @Test
    void 형식이_잘못된_JSON은_잘못된_요청으로_응답한다() throws Exception {
        mockMvc.perform(post("/notifications").contentType(MediaType.APPLICATION_JSON).content("{\"requestId\":\"request-1\","))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("COMMON_001"))
                .andExpect(jsonPath("$.message").value("잘못된 요청입니다."));

        verifyNoInteractions(registerNotificationUseCase);
    }

    @Test
    void 요청_본문이_비어있으면_잘못된_요청으로_응답한다() throws Exception {
        mockMvc.perform(post("/notifications").contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("COMMON_001"))
                .andExpect(jsonPath("$.message").value("잘못된 요청입니다."));

        verifyNoInteractions(registerNotificationUseCase);
    }
}
