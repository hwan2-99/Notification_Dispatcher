package com.example.domain.notification.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.domain.notification.application.port.out.NotificationEventPublisher;
import com.example.domain.notification.application.port.out.NotificationRepository;
import com.example.domain.notification.application.port.out.NotificationSendResult;
import com.example.domain.notification.application.port.out.NotificationSender;
import com.example.domain.notification.entity.Notification;
import com.example.domain.notification.entity.NotificationChannel;
import com.example.domain.notification.entity.NotificationStatus;
import com.example.domain.notification.event.NotificationEvent;
import com.example.global.exception.BusinessException;
import com.example.global.exception.ErrorCode;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class NotificationServiceTest {

    @Mock
    private NotificationRepository notificationRepository;

    @Mock
    private NotificationEventPublisher eventPublisher;

    @Mock
    private NotificationSender notificationSender;

    @Spy
    private NotificationRetryPolicy retryPolicy = new NotificationRetryPolicy(3, List.of(Duration.ofSeconds(1), Duration.ofSeconds(5), Duration.ofSeconds(15)));

    @InjectMocks
    private NotificationService notificationService;

    @Test
    void 알림_발송_요청을_등록할_수_있다() {
        RegisterNotificationCommand command = createCommand("order-1001-payment-completed");
        when(notificationRepository.findByRequestId(command.requestId())).thenReturn(Optional.empty());
        when(notificationRepository.save(any(Notification.class))).thenAnswer(invocation -> invocation.getArgument(0));

        NotificationResult result = notificationService.register(command);

        assertThat(result.requestId()).isEqualTo(command.requestId());
        assertThat(result.status()).isEqualTo(NotificationStatus.PENDING);
        assertThat(result.requestedAt()).isNotNull();
        verify(notificationRepository).save(any(Notification.class));
        verify(eventPublisher).publish(any(NotificationEvent.class));
    }

    @Test
    void 동일한_요청을_다시_등록하면_기존_접수_결과를_반환한다() {
        RegisterNotificationCommand command = createCommand("order-1001-payment-completed");
        Notification existingNotification = restoreNotification(NotificationStatus.PENDING, null);
        when(notificationRepository.findByRequestId(command.requestId())).thenReturn(Optional.of(existingNotification));

        NotificationResult result = notificationService.register(command);

        assertThat(result.id()).isEqualTo(existingNotification.getId());
        assertThat(result.requestId()).isEqualTo(command.requestId());
        assertThat(result.status()).isEqualTo(NotificationStatus.PENDING);
        verify(notificationRepository, never()).save(any(Notification.class));
        verify(eventPublisher, never()).publish(any());
    }

    @Test
    void 동일한_요청_아이디에_다른_내용을_등록하면_충돌_예외가_발생한다() {
        RegisterNotificationCommand command = new RegisterNotificationCommand("order-1001-payment-completed", "other@example.com", NotificationChannel.EMAIL, "결제 완료", "주문 결제가 완료되었습니다.");
        Notification existingNotification = restoreNotification(NotificationStatus.PENDING, null);
        when(notificationRepository.findByRequestId(command.requestId())).thenReturn(Optional.of(existingNotification));

        assertThatThrownBy(() -> notificationService.register(command))
                .isInstanceOfSatisfying(BusinessException.class, exception -> assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.IDEMPOTENCY_KEY_CONFLICT));
        verify(notificationRepository, never()).save(any(Notification.class));
        verify(eventPublisher, never()).publish(any());
    }

    @Test
    void 동시_요청으로_중복_저장이_발생하면_중복_알림_예외로_변환한다() {
        RegisterNotificationCommand command = createCommand("order-1001-payment-completed");
        when(notificationRepository.findByRequestId(command.requestId())).thenReturn(Optional.empty());
        when(notificationRepository.save(any(Notification.class))).thenThrow(new BusinessException(ErrorCode.DUPLICATE_NOTIFICATION));

        assertThatThrownBy(() -> notificationService.register(command))
                .isInstanceOfSatisfying(BusinessException.class, exception -> assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.DUPLICATE_NOTIFICATION));
        verify(eventPublisher, never()).publish(any());
    }

    @Test
    void 요청_아이디로_접수된_알림을_조회할_수_있다() {
        Notification notification = restoreNotification(NotificationStatus.PENDING, null);
        when(notificationRepository.findByRequestId(notification.getRequestId())).thenReturn(Optional.of(notification));

        NotificationResult result = notificationService.getByRequestId(notification.getRequestId());

        assertThat(result.id()).isEqualTo(notification.getId());
        assertThat(result.requestId()).isEqualTo(notification.getRequestId());
        assertThat(result.status()).isEqualTo(NotificationStatus.PENDING);
    }

    @Test
    void 접수되지_않은_요청_아이디로_알림을_조회할_수_없다() {
        when(notificationRepository.findByRequestId("unknown-request")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> notificationService.getByRequestId("unknown-request"))
                .isInstanceOfSatisfying(BusinessException.class, exception -> assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.NOTIFICATION_NOT_FOUND));
    }

    @Test
    void 대기_중인_알림을_발송하면_발송_완료_상태가_된다() {
        Notification pendingNotification = createNotification("order-1001-payment-completed");
        Notification processingNotification = restoreNotification(NotificationStatus.PROCESSING, null);
        NotificationEvent event = new NotificationEvent(pendingNotification.getRequestId());
        when(notificationRepository.findByRequestId(event.requestId())).thenReturn(Optional.of(pendingNotification)).thenReturn(Optional.of(processingNotification));
        when(notificationRepository.claimForSending(event.requestId())).thenReturn(true);
        when(notificationSender.send(processingNotification)).thenReturn(NotificationSendResult.success(200));

        notificationService.send(event);

        assertThat(processingNotification.isSent()).isTrue();
        assertThat(processingNotification.getNotificationDate().getSentAt()).isNotNull();
        verify(notificationSender).send(processingNotification);
        verify(notificationRepository).save(processingNotification);
    }

    @Test
    void 예상하지_못한_발송_예외가_발생하면_발송_결과를_저장하지_않는다() {
        Notification pendingNotification = createNotification("order-1001-payment-completed");
        Notification processingNotification = restoreNotification(NotificationStatus.PROCESSING, null);
        NotificationEvent event = new NotificationEvent(pendingNotification.getRequestId());
        when(notificationRepository.findByRequestId(event.requestId())).thenReturn(Optional.of(pendingNotification)).thenReturn(Optional.of(processingNotification));
        when(notificationRepository.claimForSending(event.requestId())).thenReturn(true);
        doThrow(new IllegalStateException("Mock API 발송 실패")).when(notificationSender).send(processingNotification);

        assertThatThrownBy(() -> notificationService.send(event)).isInstanceOf(IllegalStateException.class);

        assertThat(processingNotification.getStatus()).isEqualTo(NotificationStatus.PROCESSING);
        assertThat(processingNotification.getNotificationDate().getSentAt()).isNull();
        verify(notificationRepository, never()).save(processingNotification);
    }

    @Test
    void 재시도_가능한_발송_실패는_재시도_대기_상태로_저장한다() {
        Notification pendingNotification = createNotification("order-1001-payment-completed");
        Notification processingNotification = restoreNotification(NotificationStatus.PROCESSING, null);
        NotificationEvent event = new NotificationEvent(pendingNotification.getRequestId());
        when(notificationRepository.findByRequestId(event.requestId())).thenReturn(Optional.of(pendingNotification)).thenReturn(Optional.of(processingNotification));
        when(notificationRepository.claimForSending(event.requestId())).thenReturn(true);
        when(notificationSender.send(processingNotification)).thenReturn(NotificationSendResult.retryableFailure(503, "Mock API HTTP 503"));

        notificationService.send(event);

        assertThat(processingNotification.getStatus()).isEqualTo(NotificationStatus.RETRY_WAIT);
        assertThat(processingNotification.getNotificationRetry().getRetryCount()).isEqualTo(1);
        assertThat(processingNotification.getNotificationRetry().getLastError()).isEqualTo("Mock API HTTP 503");
        assertThat(processingNotification.getNotificationRetry().getNextRetryAt()).isAfter(processingNotification.getNotificationRetry().getLastAttemptAt());
        verify(notificationRepository).save(processingNotification);
    }

    @Test
    void 재시도할_수_없는_발송_실패는_실패_상태로_저장한다() {
        Notification pendingNotification = createNotification("order-1001-payment-completed");
        Notification processingNotification = restoreNotification(NotificationStatus.PROCESSING, null);
        NotificationEvent event = new NotificationEvent(pendingNotification.getRequestId());
        when(notificationRepository.findByRequestId(event.requestId())).thenReturn(Optional.of(pendingNotification)).thenReturn(Optional.of(processingNotification));
        when(notificationRepository.claimForSending(event.requestId())).thenReturn(true);
        when(notificationSender.send(processingNotification)).thenReturn(NotificationSendResult.permanentFailure(400, "Mock API HTTP 400"));

        notificationService.send(event);

        assertThat(processingNotification.getStatus()).isEqualTo(NotificationStatus.FAILED);
        assertThat(processingNotification.getNotificationRetry().getLastError()).isEqualTo("Mock API HTTP 400");
        assertThat(processingNotification.getNotificationRetry().getNextRetryAt()).isNull();
        verify(notificationRepository).save(processingNotification);
    }

    @Test
    void 발송_여부를_확인할_수_없는_실패는_발송_불명_상태로_저장한다() {
        Notification pendingNotification = createNotification("order-1001-payment-completed");
        Notification processingNotification = restoreNotification(NotificationStatus.PROCESSING, null);
        NotificationEvent event = new NotificationEvent(pendingNotification.getRequestId());
        when(notificationRepository.findByRequestId(event.requestId())).thenReturn(Optional.of(pendingNotification)).thenReturn(Optional.of(processingNotification));
        when(notificationRepository.claimForSending(event.requestId())).thenReturn(true);
        when(notificationSender.send(processingNotification)).thenReturn(NotificationSendResult.deliveryUnknown("read timed out"));

        notificationService.send(event);

        assertThat(processingNotification.getStatus()).isEqualTo(NotificationStatus.DELIVERY_UNKNOWN);
        assertThat(processingNotification.getNotificationRetry().getRetryCount()).isZero();
        assertThat(processingNotification.getNotificationRetry().getLastError()).isEqualTo("read timed out");
        assertThat(processingNotification.getNotificationRetry().getNextRetryAt()).isNull();
        verify(notificationRepository).save(processingNotification);
    }

    @Test
    void 최대_재시도를_소진한_발송_실패는_Dead_상태로_저장한다() {
        Notification pendingNotification = createNotification("order-1001-payment-completed");
        Notification processingNotification = restoreNotification(NotificationStatus.PROCESSING, null, 3);
        NotificationEvent event = new NotificationEvent(pendingNotification.getRequestId());
        when(notificationRepository.findByRequestId(event.requestId())).thenReturn(Optional.of(pendingNotification)).thenReturn(Optional.of(processingNotification));
        when(notificationRepository.claimForSending(event.requestId())).thenReturn(true);
        when(notificationSender.send(processingNotification)).thenReturn(NotificationSendResult.retryableFailure(503, "Mock API HTTP 503"));

        notificationService.send(event);

        assertThat(processingNotification.getStatus()).isEqualTo(NotificationStatus.DEAD);
        assertThat(processingNotification.getNotificationRetry().getRetryCount()).isEqualTo(3);
        assertThat(processingNotification.getNotificationRetry().getLastError()).isEqualTo("Mock API HTTP 503");
        verify(notificationRepository).save(processingNotification);
    }

    @Test
    void 다른_소비자가_알림을_선점했으면_중복_발송하지_않는다() {
        Notification notification = createNotification("order-1001-payment-completed");
        NotificationEvent event = new NotificationEvent(notification.getRequestId());
        when(notificationRepository.findByRequestId(event.requestId())).thenReturn(Optional.of(notification));
        when(notificationRepository.claimForSending(event.requestId())).thenReturn(false);

        notificationService.send(event);

        verify(notificationSender, never()).send(any());
        verify(notificationRepository, never()).save(any());
    }

    @Test
    void 이미_발송된_알림은_중복_발송하지_않는다() {
        LocalDateTime firstSentAt = LocalDateTime.of(2026, 11, 3, 12, 0);
        Notification notification = restoreNotification(NotificationStatus.SENT, firstSentAt);
        NotificationEvent event = new NotificationEvent(notification.getRequestId());
        when(notificationRepository.findByRequestId(event.requestId())).thenReturn(Optional.of(notification));

        notificationService.send(event);

        assertThat(notification.getNotificationDate().getSentAt()).isEqualTo(firstSentAt);
        verify(notificationRepository, never()).claimForSending(any());
        verify(notificationSender, never()).send(any());
        verify(notificationRepository, never()).save(any());
    }

    @Test
    void 등록되지_않은_알림은_발송할_수_없다() {
        Notification notification = createNotification("order-1001-payment-completed");
        NotificationEvent event = new NotificationEvent(notification.getRequestId());
        when(notificationRepository.findByRequestId(event.requestId())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> notificationService.send(event))
                .isInstanceOfSatisfying(BusinessException.class, exception -> assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.NOTIFICATION_NOT_FOUND));
    }

    private RegisterNotificationCommand createCommand(String requestId) {
        return new RegisterNotificationCommand(requestId, "user@example.com", NotificationChannel.EMAIL, "결제 완료", "주문 결제가 완료되었습니다.");
    }

    private Notification createNotification(String requestId) {
        return Notification.create(requestId, "user@example.com", NotificationChannel.EMAIL, "결제 완료", "주문 결제가 완료되었습니다.", LocalDateTime.of(2026, 11, 3, 11, 0));
    }

    private Notification restoreNotification(NotificationStatus status, LocalDateTime sentAt) {
        return Notification.restore(1L, "order-1001-payment-completed", "user@example.com", NotificationChannel.EMAIL, "결제 완료", "주문 결제가 완료되었습니다.", status, LocalDateTime.of(2026, 11, 3, 11, 0), sentAt);
    }

    private Notification restoreNotification(NotificationStatus status, LocalDateTime sentAt, int retryCount) {
        return Notification.restore(1L, "order-1001-payment-completed", "user@example.com", NotificationChannel.EMAIL, "결제 완료", "주문 결제가 완료되었습니다.", status, LocalDateTime.of(2026, 11, 3, 11, 0), sentAt, retryCount, "이전 실패", LocalDateTime.of(2026, 11, 3, 11, 30), null);
    }
}
