package com.example.api.notification;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.domain.notification.application.DeliveryResult;
import com.example.domain.notification.application.NotificationCursor;
import com.example.domain.notification.application.NotificationHistoryItem;
import com.example.domain.notification.application.NotificationHistoryResult;
import com.example.domain.notification.application.port.in.GetNotificationHistoryUseCase;
import com.example.domain.notification.entity.NotificationChannel;
import com.example.domain.notification.entity.NotificationStatus;
import com.example.global.exception.GlobalExceptionHandler;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

@ExtendWith(MockitoExtension.class)
class NotificationHistoryControllerTest {

    @Mock
    private GetNotificationHistoryUseCase getNotificationHistoryUseCase;

    private final NotificationCursorCodec cursorCodec = new NotificationCursorCodec();
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        NotificationHistoryController controller = new NotificationHistoryController(getNotificationHistoryUseCase, cursorCodec);
        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void 요청자의_최근_7일_알림을_cursor로_조회한다() throws Exception {
        NotificationCursor nextCursor = new NotificationCursor(
                LocalDate.of(2026, 11, 30),
                LocalDateTime.of(2026, 11, 30, 10, 0),
                1L
        );
        NotificationHistoryItem item = new NotificationHistoryItem(
                1L,
                "request-1",
                "user@example.com",
                NotificationChannel.EMAIL,
                "제목",
                "내용",
                NotificationStatus.SENT,
                DeliveryResult.SUCCESS,
                LocalDateTime.of(2026, 11, 30, 10, 0),
                LocalDateTime.of(2026, 11, 30, 10, 1)
        );
        when(getNotificationHistoryUseCase.getHistory("requester-1", DeliveryResult.SUCCESS, null, 1))
                .thenReturn(new NotificationHistoryResult(List.of(item), nextCursor, true, 1));

        mockMvc.perform(get("/requesters/{requesterId}/notifications", "requester-1")
                        .param("deliveryResult", "SUCCESS")
                        .param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[0].requestId").value("request-1"))
                .andExpect(jsonPath("$.data.content[0].deliveryResult").value("SUCCESS"))
                .andExpect(jsonPath("$.data.nextCursor").value(cursorCodec.encode(nextCursor)))
                .andExpect(jsonPath("$.data.hasNext").value(true));
    }

    @Test
    void 잘못된_cursor는_잘못된_요청으로_응답한다() throws Exception {
        mockMvc.perform(get("/requesters/{requesterId}/notifications", "requester-1")
                        .param("cursor", "invalid-cursor"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMON_001"));

        verifyNoInteractions(getNotificationHistoryUseCase);
    }

    @Test
    void 지원하지_않는_발송_결과_필터는_잘못된_요청으로_응답한다() throws Exception {
        mockMvc.perform(get("/requesters/{requesterId}/notifications", "requester-1")
                        .param("deliveryResult", "INVALID"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMON_001"));

        verifyNoInteractions(getNotificationHistoryUseCase);
    }
}
