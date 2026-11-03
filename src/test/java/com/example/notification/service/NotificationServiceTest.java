package com.example.notification.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.common.exception.ErrorCode;
import com.example.notification.domain.Notification;
import com.example.notification.domain.NotificationChannel;
import com.example.notification.domain.NotificationStatus;
import com.example.notification.dto.request.NotificationRequest;
import com.example.notification.dto.response.NotificationResponse;
import com.example.notification.event.NotificationEvent;
import com.example.notification.exception.NotificationException;
import com.example.notification.producer.NotificationProducer;
import com.example.notification.repository.NotificationRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

@ExtendWith(MockitoExtension.class)
class NotificationServiceTest {

    @Mock
    private NotificationRepository notificationRepository;

    @Mock
    private NotificationProducer notificationProducer;

    @InjectMocks
    private NotificationService notificationService;

    @Test
    void 알림_발송_요청을_등록할_수_있다() {
        NotificationRequest request = createRequest("order-1001-payment-completed");
        when(notificationRepository.existsByRequestId(request.requestId())).thenReturn(false);
        when(notificationRepository.save(any(Notification.class))).thenAnswer(invocation -> invocation.getArgument(0));

        NotificationResponse response = notificationService.register(request);

        assertThat(response.requestId()).isEqualTo(request.requestId());
        assertThat(response.status()).isEqualTo(NotificationStatus.PENDING);
        assertThat(response.requestedAt()).isNotNull();
        verify(notificationRepository).save(any(Notification.class));
        verify(notificationProducer).send(any(NotificationEvent.class));
    }

    @Test
    void 이미_등록된_요청_아이디로_알림을_중복_등록할_수_없다() {
        NotificationRequest request = createRequest("order-1001-payment-completed");
        when(notificationRepository.existsByRequestId(request.requestId())).thenReturn(true);

        assertThatThrownBy(() -> notificationService.register(request))
                .isInstanceOfSatisfying(NotificationException.class, exception -> assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.DUPLICATE_NOTIFICATION));
        verify(notificationRepository, never()).save(any(Notification.class));
        verify(notificationProducer, never()).send(any(NotificationEvent.class));
    }

    @Test
    void 동시_요청으로_중복_저장이_발생하면_중복_알림_예외로_변환한다() {
        NotificationRequest request = createRequest("order-1001-payment-completed");
        when(notificationRepository.existsByRequestId(request.requestId())).thenReturn(false);
        when(notificationRepository.save(any(Notification.class))).thenThrow(new DataIntegrityViolationException("duplicate requestId"));

        assertThatThrownBy(() -> notificationService.register(request))
                .isInstanceOfSatisfying(NotificationException.class, exception -> assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.DUPLICATE_NOTIFICATION));
        verify(notificationProducer, never()).send(any(NotificationEvent.class));
    }

    private NotificationRequest createRequest(String requestId) {
        return new NotificationRequest(requestId, "user@example.com", NotificationChannel.EMAIL, "결제 완료", "주문 결제가 완료되었습니다.");
    }
}
