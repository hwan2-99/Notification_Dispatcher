package com.example.domain.notification.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.domain.notification.application.port.out.NotificationRepository;
import com.example.domain.notification.application.port.out.NotificationSendResult;
import com.example.domain.notification.application.port.out.NotificationSender;
import com.example.domain.notification.entity.Notification;
import com.example.domain.notification.entity.NotificationChannel;
import com.example.domain.notification.entity.NotificationStatus;
import com.example.domain.notification.event.NotificationEvent;
import com.example.global.exception.BusinessException;
import com.example.global.exception.ErrorCode;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Optional;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.TimeZone;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class NotificationServiceTest {

    private static final String PROCESSING_ATTEMPT_ID = "attempt-a";
    private static final ZoneId SEOUL_ZONE = ZoneId.of("Asia/Seoul");
    private static final Clock FIXED_SEOUL_CLOCK = Clock.fixed(Instant.parse("2026-12-04T15:30:00Z"), SEOUL_ZONE);
    private static final LocalDateTime REQUESTED_AT = LocalDateTime.of(2026, 12, 5, 0, 30);

    @Mock
    private NotificationRepository notificationRepository;

    @Mock
    private NotificationOutboxService notificationOutboxService;

    @Mock
    private NotificationSender notificationSender;

    @Mock
    private NotificationClaimService notificationClaimService;

    @Mock
    private NotificationResultService notificationResultService;

    private NotificationService notificationService;

    @BeforeEach
    void setUp() {
        notificationService = new NotificationService(
                notificationRepository,
                notificationOutboxService,
                notificationSender,
                notificationClaimService,
                notificationResultService,
                FIXED_SEOUL_CLOCK
        );
    }

    @Test
    void 알림_발송_요청을_등록할_수_있다() {
        RegisterNotificationCommand command = createCommand("order-1001-payment-completed");
        when(notificationRepository.findByRequestId(command.requestId())).thenReturn(Optional.empty());
        when(notificationRepository.save(any(Notification.class))).thenAnswer(invocation -> invocation.getArgument(0));

        NotificationResult result = notificationService.register(command);

        assertThat(result.requestId()).isEqualTo(command.requestId());
        assertThat(result.status()).isEqualTo(NotificationStatus.PENDING);
        assertThat(result.requestedAt()).isEqualTo(REQUESTED_AT);
        verify(notificationRepository).save(any(Notification.class));
        verify(notificationOutboxService).append(command.requestId());
    }

    @Test
    void JVM_기본_시간대가_UTC여도_한국_시간을_기준으로_알림을_등록한다() {
        TimeZone originalTimeZone = TimeZone.getDefault();
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
            RegisterNotificationCommand command = createCommand("utc-server-request");
            when(notificationRepository.findByRequestId(command.requestId())).thenReturn(Optional.empty());
            when(notificationRepository.save(any(Notification.class))).thenAnswer(invocation -> invocation.getArgument(0));

            NotificationResult result = notificationService.register(command);

            assertThat(result.requestedAt()).isEqualTo(REQUESTED_AT);
        } finally {
            TimeZone.setDefault(originalTimeZone);
        }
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
        verify(notificationOutboxService, never()).append(any());
    }

    @Test
    void 동일한_요청_아이디에_다른_내용을_등록하면_충돌_예외가_발생한다() {
        RegisterNotificationCommand command = new RegisterNotificationCommand("order-1001-payment-completed", "requester-1", "other@example.com", NotificationChannel.EMAIL, "결제 완료", "주문 결제가 완료되었습니다.");
        Notification existingNotification = restoreNotification(NotificationStatus.PENDING, null);
        when(notificationRepository.findByRequestId(command.requestId())).thenReturn(Optional.of(existingNotification));

        assertThatThrownBy(() -> notificationService.register(command))
                .isInstanceOfSatisfying(BusinessException.class, exception -> assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.IDEMPOTENCY_KEY_CONFLICT));
        verify(notificationRepository, never()).save(any(Notification.class));
        verify(notificationOutboxService, never()).append(any());
    }

    @Test
    void 동시_요청으로_중복_저장이_발생하면_중복_알림_예외로_변환한다() {
        RegisterNotificationCommand command = createCommand("order-1001-payment-completed");
        when(notificationRepository.findByRequestId(command.requestId())).thenReturn(Optional.empty());
        when(notificationRepository.save(any(Notification.class))).thenThrow(new BusinessException(ErrorCode.DUPLICATE_NOTIFICATION));

        assertThatThrownBy(() -> notificationService.register(command))
                .isInstanceOfSatisfying(BusinessException.class, exception -> assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.DUPLICATE_NOTIFICATION));
        verify(notificationOutboxService, never()).append(any());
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
    void 선점한_알림을_발송하고_결과를_저장한다() {
        Notification processingNotification = restoreNotification(NotificationStatus.PROCESSING, null);
        NotificationEvent event = new NotificationEvent(processingNotification.getRequestId());
        NotificationSendResult sendResult = NotificationSendResult.success(200);
        when(notificationClaimService.claim(event.requestId())).thenReturn(Optional.of(claimed(processingNotification)));
        when(notificationSender.send(processingNotification)).thenReturn(sendResult);
        when(notificationResultService.complete(event.requestId(), PROCESSING_ATTEMPT_ID, sendResult)).thenReturn(true);

        notificationService.send(event);

        verify(notificationSender).send(processingNotification);
        verify(notificationResultService).complete(event.requestId(), PROCESSING_ATTEMPT_ID, sendResult);
    }

    @Test
    void 재시도_가능한_발송_실패는_결과를_저장한_후_재시도_예외를_발생시킨다() {
        Notification processingNotification = restoreNotification(NotificationStatus.PROCESSING, null);
        NotificationEvent event = new NotificationEvent(processingNotification.getRequestId());
        NotificationSendResult sendResult = NotificationSendResult.retryableFailure(503, "Mock API HTTP 503");
        when(notificationClaimService.claim(event.requestId())).thenReturn(Optional.of(claimed(processingNotification)));
        when(notificationSender.send(processingNotification)).thenReturn(sendResult);
        when(notificationResultService.complete(event.requestId(), PROCESSING_ATTEMPT_ID, sendResult)).thenReturn(true);

        assertThatThrownBy(() -> notificationService.send(event))
                .isInstanceOfSatisfying(NotificationRetryableException.class, exception -> assertThat(exception.getRequestId()).isEqualTo(event.requestId()));

        verify(notificationResultService).complete(event.requestId(), PROCESSING_ATTEMPT_ID, sendResult);
    }

    @Test
    void Retry_After가_있는_발송_실패는_Kafka_Retry_Topic으로_즉시_전달하지_않는다() {
        Notification processingNotification = restoreNotification(NotificationStatus.PROCESSING, null);
        NotificationEvent event = new NotificationEvent(processingNotification.getRequestId());
        NotificationSendResult sendResult = NotificationSendResult.retryableFailure(429, "Mock API HTTP 429", Duration.ofSeconds(30));
        when(notificationClaimService.claim(event.requestId())).thenReturn(Optional.of(claimed(processingNotification)));
        when(notificationSender.send(processingNotification)).thenReturn(sendResult);
        when(notificationResultService.complete(event.requestId(), PROCESSING_ATTEMPT_ID, sendResult)).thenReturn(true);

        notificationService.send(event);

        verify(notificationResultService).complete(event.requestId(), PROCESSING_ATTEMPT_ID, sendResult);
    }

    @Test
    void 다른_소비자가_알림을_선점했으면_중복_발송하지_않는다() {
        NotificationEvent event = new NotificationEvent("order-1001-payment-completed");
        when(notificationClaimService.claim(event.requestId())).thenReturn(Optional.empty());

        notificationService.send(event);

        verify(notificationSender, never()).send(any());
        verify(notificationResultService, never()).complete(any(), any(), any());
    }

    @Test
    void 예상하지_못한_발송_예외가_발생하면_결과를_저장하지_않는다() {
        Notification processingNotification = restoreNotification(NotificationStatus.PROCESSING, null);
        NotificationEvent event = new NotificationEvent(processingNotification.getRequestId());
        when(notificationClaimService.claim(event.requestId())).thenReturn(Optional.of(claimed(processingNotification)));
        doThrow(new IllegalStateException("Mock API 발송 실패")).when(notificationSender).send(processingNotification);

        assertThatThrownBy(() -> notificationService.send(event)).isInstanceOf(IllegalStateException.class);

        verify(notificationResultService, never()).complete(any(), any(), any());
    }

    @Test
    void 선점권을_잃은_재시도_결과는_Kafka_재시도_예외를_발생시키지_않는다() {
        Notification processingNotification = restoreNotification(NotificationStatus.PROCESSING, null);
        NotificationEvent event = new NotificationEvent(processingNotification.getRequestId());
        NotificationSendResult sendResult = NotificationSendResult.retryableFailure(503, "Mock API HTTP 503");
        when(notificationClaimService.claim(event.requestId())).thenReturn(Optional.of(claimed(processingNotification)));
        when(notificationSender.send(processingNotification)).thenReturn(sendResult);
        when(notificationResultService.complete(event.requestId(), PROCESSING_ATTEMPT_ID, sendResult)).thenReturn(false);

        notificationService.send(event);

        verify(notificationResultService).complete(event.requestId(), PROCESSING_ATTEMPT_ID, sendResult);
    }

    @Test
    void 외부_발송_성공_후_SENT_저장_전에_종료돼도_requestId_멱등키로_중복_발송하지_않는다() {
        Notification processingNotification = restoreNotification(NotificationStatus.PROCESSING, null);
        NotificationEvent event = new NotificationEvent(processingNotification.getRequestId());
        NotificationSendResult sendResult = NotificationSendResult.success(200);
        Set<String> providerDeliveries = new HashSet<>();
        AtomicInteger providerCalls = new AtomicInteger();
        when(notificationClaimService.claim(event.requestId()))
                .thenReturn(Optional.of(new ClaimedNotification(processingNotification, "attempt-before-shutdown")))
                .thenReturn(Optional.of(new ClaimedNotification(processingNotification, "attempt-after-recovery")));
        when(notificationSender.send(processingNotification)).thenAnswer(invocation -> {
            providerCalls.incrementAndGet();
            providerDeliveries.add(processingNotification.getRequestId());
            return sendResult;
        });
        when(notificationResultService.complete(event.requestId(), "attempt-before-shutdown", sendResult))
                .thenThrow(new SimulatedServerShutdownException());
        when(notificationResultService.complete(event.requestId(), "attempt-after-recovery", sendResult))
                .thenReturn(true);

        assertThatThrownBy(() -> notificationService.send(event))
                .isInstanceOf(SimulatedServerShutdownException.class);
        notificationService.send(event);

        assertThat(providerCalls).hasValue(2);
        assertThat(providerDeliveries).containsExactly(event.requestId());
        verify(notificationResultService).complete(event.requestId(), "attempt-after-recovery", sendResult);
    }

    private RegisterNotificationCommand createCommand(String requestId) {
        return new RegisterNotificationCommand(requestId, "requester-1", "user@example.com", NotificationChannel.EMAIL, "결제 완료", "주문 결제가 완료되었습니다.");
    }

    private Notification restoreNotification(NotificationStatus status, LocalDateTime sentAt) {
        return Notification.restore(1L, "order-1001-payment-completed", "requester-1", "user@example.com", NotificationChannel.EMAIL, "결제 완료", "주문 결제가 완료되었습니다.", status, LocalDateTime.of(2026, 11, 3, 11, 0), sentAt);
    }

    private ClaimedNotification claimed(Notification notification) {
        return new ClaimedNotification(notification, PROCESSING_ATTEMPT_ID);
    }

    private static class SimulatedServerShutdownException extends RuntimeException {
    }
}
