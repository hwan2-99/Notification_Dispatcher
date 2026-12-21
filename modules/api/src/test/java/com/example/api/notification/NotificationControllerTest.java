package com.example.api.notification;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.api.notification.dto.NotificationRequest;
import com.example.domain.notification.application.NotificationPageResult;
import com.example.domain.notification.application.NotificationResult;
import com.example.domain.notification.application.RegisterNotificationCommand;
import com.example.domain.notification.analysis.FailureAnalysis;
import com.example.domain.notification.analysis.FailureAnalysisCategory;
import com.example.domain.notification.analysis.FailureAnalysisMode;
import com.example.domain.notification.analysis.FailureAnalysisSeverity;
import com.example.domain.notification.application.port.in.GetDeadNotificationsUseCase;
import com.example.domain.notification.application.port.in.GetFailureAnalysisUseCase;
import com.example.domain.notification.application.port.in.GetNotificationUseCase;
import com.example.domain.notification.application.port.in.RegisterNotificationUseCase;
import com.example.domain.notification.application.port.in.RetryDeadNotificationUseCase;
import com.example.domain.notification.entity.NotificationChannel;
import com.example.domain.notification.entity.NotificationStatus;
import com.example.global.exception.BusinessException;
import com.example.global.exception.ErrorCode;
import com.example.global.exception.GlobalExceptionHandler;
import java.time.LocalDateTime;
import java.time.Instant;
import java.util.List;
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

    @Mock
    private GetDeadNotificationsUseCase getDeadNotificationsUseCase;

    @Mock
    private RetryDeadNotificationUseCase retryDeadNotificationUseCase;

    @Mock
    private GetFailureAnalysisUseCase getFailureAnalysisUseCase;

    @InjectMocks
    private NotificationController notificationController;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(notificationController).setControllerAdvice(new GlobalExceptionHandler()).build();
    }

    @Test
    void 알림_발송_요청을_등록하면_승인_응답을_반환한다() throws Exception {
        NotificationResult result = new NotificationResult(1L, "order-1001-payment-completed", "requester-1", "user@example.com", NotificationChannel.EMAIL, "결제 완료", "주문 결제가 완료되었습니다.", NotificationStatus.PENDING, LocalDateTime.of(2026, 11, 2, 12, 0), null);
        when(registerNotificationUseCase.register(any(RegisterNotificationCommand.class))).thenReturn(result);

        mockMvc.perform(post("/notifications").contentType(MediaType.APPLICATION_JSON).content("{\"requestId\":\"order-1001-payment-completed\",\"requesterId\":\"requester-1\",\"recipient\":\"user@example.com\",\"channel\":\"EMAIL\",\"title\":\"결제 완료\",\"content\":\"주문 결제가 완료되었습니다.\"}"))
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
        NotificationResult result = new NotificationResult(1L, "order-1001-payment-completed", "requester-1", "user@example.com", NotificationChannel.EMAIL, "결제 완료", "주문 결제가 완료되었습니다.", NotificationStatus.PENDING, LocalDateTime.of(2026, 11, 2, 12, 0), null);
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

        mockMvc.perform(post("/notifications").contentType(MediaType.APPLICATION_JSON).content("{\"requestId\":\"order-1001-payment-completed\",\"requesterId\":\"requester-1\",\"recipient\":\"other@example.com\",\"channel\":\"EMAIL\",\"title\":\"결제 완료\",\"content\":\"다른 알림 내용입니다.\"}"))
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
    void 요청_아이디로_최신_실패_분석을_조회할_수_있다() throws Exception {
        FailureAnalysis analysis = new FailureAnalysis(
                "attempt-1",
                "request-1",
                NotificationStatus.DELIVERY_UNKNOWN,
                FailureAnalysisCategory.DELIVERY_UNCERTAIN,
                FailureAnalysisSeverity.HIGH,
                "응답 유실 가능성이 있습니다.",
                "제공자 처리 결과를 먼저 확인합니다.",
                List.of("delivery-uncertain.md"),
                FailureAnalysisMode.FALLBACK,
                null,
                Instant.parse("2026-12-21T10:00:00Z")
        );
        when(getFailureAnalysisUseCase.getLatest(analysis.requestId())).thenReturn(analysis);

        mockMvc.perform(get("/notifications/requests/{requestId}/analysis", analysis.requestId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.analysisId").value("attempt-1"))
                .andExpect(jsonPath("$.data.category").value("DELIVERY_UNCERTAIN"))
                .andExpect(jsonPath("$.data.mode").value("FALLBACK"));
    }

    @Test
    void DEAD_알림을_페이지로_조회할_수_있다() throws Exception {
        NotificationResult deadResult = new NotificationResult(1L, "order-1001-payment-completed", "requester-1", "user@example.com", NotificationChannel.EMAIL, "결제 완료", "주문 결제가 완료되었습니다.", NotificationStatus.DEAD, LocalDateTime.of(2026, 11, 2, 12, 0), null, 3, "Mock API 503", LocalDateTime.of(2026, 11, 2, 12, 1), null, null);
        when(getDeadNotificationsUseCase.getDeadNotifications(0, 20))
                .thenReturn(new NotificationPageResult(List.of(deadResult), 0, 20, 1, 1));

        mockMvc.perform(get("/notifications").param("status", "DEAD"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.content[0].requestId").value(deadResult.requestId()))
                .andExpect(jsonPath("$.data.content[0].status").value("DEAD"))
                .andExpect(jsonPath("$.data.content[0].retryCount").value(3))
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.totalPages").value(1));
    }

    @Test
    void DEAD가_아닌_상태_목록은_조회할_수_없다() throws Exception {
        mockMvc.perform(get("/notifications").param("status", "FAILED"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMON_001"))
                .andExpect(jsonPath("$.message").value("현재 DEAD 상태 조회만 지원합니다."));

        verifyNoInteractions(getDeadNotificationsUseCase);
    }

    @Test
    void DEAD_알림의_수동_재처리를_요청할_수_있다() throws Exception {
        NotificationResult pendingResult = new NotificationResult(1L, "order-1001-payment-completed", "requester-1", "user@example.com", NotificationChannel.EMAIL, "결제 완료", "주문 결제가 완료되었습니다.", NotificationStatus.PENDING, LocalDateTime.of(2026, 11, 2, 12, 0), null);
        when(retryDeadNotificationUseCase.retryDeadNotification(pendingResult.requestId())).thenReturn(pendingResult);

        mockMvc.perform(post("/notifications/requests/{requestId}/retry", pendingResult.requestId()))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("알림 수동 재처리 요청이 등록되었습니다."))
                .andExpect(jsonPath("$.data.requestId").value(pendingResult.requestId()))
                .andExpect(jsonPath("$.data.status").value("PENDING"))
                .andExpect(jsonPath("$.data.retryCount").value(0));
    }

    @Test
    void DEAD가_아닌_알림의_수동_재처리를_요청하면_충돌_응답을_반환한다() throws Exception {
        String requestId = "order-1001-payment-completed";
        when(retryDeadNotificationUseCase.retryDeadNotification(requestId))
                .thenThrow(new BusinessException(ErrorCode.NOTIFICATION_NOT_RETRYABLE));

        mockMvc.perform(post("/notifications/requests/{requestId}/retry", requestId))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("NOTIFICATION_004"));
    }

    @Test
    void 지원하지_않는_알림_채널은_잘못된_요청으로_응답한다() throws Exception {
        mockMvc.perform(post("/notifications").contentType(MediaType.APPLICATION_JSON).content("{\"requestId\":\"order-1001-payment-completed\",\"requesterId\":\"requester-1\",\"recipient\":\"user@example.com\",\"channel\":\"UNKNOWN\",\"title\":\"결제 완료\",\"content\":\"주문 결제가 완료되었습니다.\"}"))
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
