package com.example.domain.notification.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.common.exception.ErrorCode;
import com.example.common.exception.NotificationException;
import com.example.domain.notification.dto.event.NotificationEvent;
import com.example.domain.notification.dto.request.NotificationRequest;
import com.example.domain.notification.dto.response.NotificationResponse;
import com.example.domain.notification.entity.Notification;
import com.example.domain.notification.entity.NotificationChannel;
import com.example.domain.notification.entity.NotificationStatus;
import com.example.domain.notification.repository.NotificationRepository;
import java.time.LocalDateTime;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;

@ExtendWith(MockitoExtension.class)
class NotificationServiceTest {

    @Mock
    private NotificationRepository notificationRepository;

    @Mock
    private ApplicationEventPublisher eventPublisher;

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
        verify(eventPublisher).publishEvent(any(NotificationEvent.class));
    }

    @Test
    void 이미_등록된_요청_아이디로_알림을_중복_등록할_수_없다() {
        NotificationRequest request = createRequest("order-1001-payment-completed");
        when(notificationRepository.existsByRequestId(request.requestId())).thenReturn(true);

        assertThatThrownBy(() -> notificationService.register(request))
                .isInstanceOfSatisfying(NotificationException.class, exception -> assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.DUPLICATE_NOTIFICATION));
        verify(notificationRepository, never()).save(any(Notification.class));
        verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    void 동시_요청으로_중복_저장이_발생하면_중복_알림_예외로_변환한다() {
        NotificationRequest request = createRequest("order-1001-payment-completed");
        when(notificationRepository.existsByRequestId(request.requestId())).thenReturn(false);
        when(notificationRepository.save(any(Notification.class))).thenThrow(new DataIntegrityViolationException("duplicate requestId"));

        assertThatThrownBy(() -> notificationService.register(request))
                .isInstanceOfSatisfying(NotificationException.class, exception -> assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.DUPLICATE_NOTIFICATION));
        verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    void 대기_중인_알림을_발송하면_발송_완료_상태가_된다() {
        Notification notification = createNotification("order-1001-payment-completed");
        NotificationEvent event = NotificationEvent.from(notification);
        when(notificationRepository.findByRequestId(event.requestId())).thenReturn(Optional.of(notification));

        notificationService.send(event);

        assertThat(notification.isSent()).isTrue();
        assertThat(notification.getNotificationDate().getSentAt()).isNotNull();
    }

    @Test
    void 이미_발송된_알림은_중복_발송하지_않는다() {
        Notification notification = createNotification("order-1001-payment-completed");
        LocalDateTime firstSentAt = LocalDateTime.of(2026, 11, 3, 12, 0);
        notification.markAsSent(firstSentAt);
        NotificationEvent event = NotificationEvent.from(notification);
        when(notificationRepository.findByRequestId(event.requestId())).thenReturn(Optional.of(notification));

        notificationService.send(event);

        assertThat(notification.getNotificationDate().getSentAt()).isEqualTo(firstSentAt);
    }

    @Test
    void 등록되지_않은_알림은_발송할_수_없다() {
        Notification notification = createNotification("order-1001-payment-completed");
        NotificationEvent event = NotificationEvent.from(notification);
        when(notificationRepository.findByRequestId(event.requestId())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> notificationService.send(event))
                .isInstanceOfSatisfying(NotificationException.class, exception -> assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.NOTIFICATION_NOT_FOUND));
    }

    private NotificationRequest createRequest(String requestId) {
        return new NotificationRequest(requestId, "user@example.com", NotificationChannel.EMAIL, "결제 완료", "주문 결제가 완료되었습니다.");
    }

    private Notification createNotification(String requestId) {
        return Notification.create(requestId, "user@example.com", NotificationChannel.EMAIL, "결제 완료", "주문 결제가 완료되었습니다.", LocalDateTime.of(2026, 11, 3, 11, 0));
    }
}
