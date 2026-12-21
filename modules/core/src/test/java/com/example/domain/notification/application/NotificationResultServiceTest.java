package com.example.domain.notification.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.domain.notification.application.port.out.NotificationRepository;
import com.example.domain.notification.application.port.out.NotificationSendResult;
import com.example.domain.notification.application.port.out.FailureAnalysisEventPublisher;
import com.example.domain.notification.entity.Notification;
import com.example.domain.notification.entity.NotificationChannel;
import com.example.domain.notification.entity.NotificationStatus;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class NotificationResultServiceTest {

    private static final String REQUEST_ID = "order-1001-payment-completed";
    private static final String PROCESSING_ATTEMPT_ID = "attempt-a";

    @Mock
    private NotificationRepository notificationRepository;

    @Mock
    private FailureAnalysisEventPublisher failureAnalysisEventPublisher;

    private NotificationResultService notificationResultService;

    @BeforeEach
    void setUp() {
        NotificationRetryPolicy retryPolicy = new NotificationRetryPolicy(3, List.of(Duration.ofSeconds(1), Duration.ofSeconds(5), Duration.ofSeconds(15)));
        notificationResultService = new NotificationResultService(notificationRepository, retryPolicy, failureAnalysisEventPublisher);
    }

    @Test
    void 발송_성공_결과를_저장할_수_있다() {
        when(notificationRepository.markAsSent(eq(REQUEST_ID), eq(PROCESSING_ATTEMPT_ID), any(LocalDateTime.class))).thenReturn(true);

        assertThat(notificationResultService.complete(REQUEST_ID, PROCESSING_ATTEMPT_ID, NotificationSendResult.success(200))).isTrue();

        verify(notificationRepository).markAsSent(eq(REQUEST_ID), eq(PROCESSING_ATTEMPT_ID), any(LocalDateTime.class));
        verify(failureAnalysisEventPublisher, never()).publish(any());
    }

    @Test
    void 재시도_가능한_실패는_재시도_대기_상태로_저장한다() {
        Notification notification = createProcessingNotification(0);
        when(notificationRepository.findClaimedForUpdate(REQUEST_ID, PROCESSING_ATTEMPT_ID)).thenReturn(Optional.of(notification));

        notificationResultService.complete(REQUEST_ID, PROCESSING_ATTEMPT_ID, NotificationSendResult.retryableFailure(503, "Mock API HTTP 503"));

        assertThat(notification.getStatus()).isEqualTo(NotificationStatus.RETRY_WAIT);
        assertThat(notification.getNotificationRetry().getRetryCount()).isEqualTo(1);
        assertThat(notification.getNotificationRetry().getLastError()).isEqualTo("Mock API HTTP 503");
        assertThat(notification.getNotificationRetry().getNextRetryAt()).isAfter(notification.getNotificationRetry().getLastAttemptAt());
        assertThat(notification.getNotificationRetry().getProcessingStartedAt()).isNull();
        assertThat(notification.getNotificationRetry().isServerDirectedRetry()).isFalse();
        verify(notificationRepository).save(notification);
        verify(failureAnalysisEventPublisher).publish(any());
    }

    @Test
    void Retry_After가_있으면_외부_API가_지정한_시각까지_재시도를_기다린다() {
        Notification notification = createProcessingNotification(0);
        when(notificationRepository.findClaimedForUpdate(REQUEST_ID, PROCESSING_ATTEMPT_ID)).thenReturn(Optional.of(notification));

        notificationResultService.complete(REQUEST_ID, PROCESSING_ATTEMPT_ID, NotificationSendResult.retryableFailure(429, "Mock API HTTP 429", Duration.ofSeconds(30)));

        assertThat(notification.getStatus()).isEqualTo(NotificationStatus.RETRY_WAIT);
        assertThat(Duration.between(
                notification.getNotificationRetry().getLastAttemptAt(),
                notification.getNotificationRetry().getNextRetryAt()
        )).isEqualTo(Duration.ofSeconds(30));
        assertThat(notification.getNotificationRetry().isServerDirectedRetry()).isTrue();
        verify(notificationRepository).save(notification);
    }

    @Test
    void 재시도할_수_없는_실패는_실패_상태로_저장한다() {
        Notification notification = createProcessingNotification(0);
        when(notificationRepository.findClaimedForUpdate(REQUEST_ID, PROCESSING_ATTEMPT_ID)).thenReturn(Optional.of(notification));

        notificationResultService.complete(REQUEST_ID, PROCESSING_ATTEMPT_ID, NotificationSendResult.permanentFailure(400, "Mock API HTTP 400"));

        assertThat(notification.getStatus()).isEqualTo(NotificationStatus.FAILED);
        assertThat(notification.getNotificationRetry().getLastError()).isEqualTo("Mock API HTTP 400");
        assertThat(notification.getNotificationRetry().getNextRetryAt()).isNull();
        assertThat(notification.getNotificationRetry().getProcessingStartedAt()).isNull();
        verify(notificationRepository).save(notification);
    }

    @Test
    void 발송_여부를_확인할_수_없는_실패는_발송_불명_상태로_저장한다() {
        Notification notification = createProcessingNotification(0);
        when(notificationRepository.findClaimedForUpdate(REQUEST_ID, PROCESSING_ATTEMPT_ID)).thenReturn(Optional.of(notification));

        notificationResultService.complete(REQUEST_ID, PROCESSING_ATTEMPT_ID, NotificationSendResult.deliveryUnknown("read timed out"));

        assertThat(notification.getStatus()).isEqualTo(NotificationStatus.DELIVERY_UNKNOWN);
        assertThat(notification.getNotificationRetry().getRetryCount()).isZero();
        assertThat(notification.getNotificationRetry().getLastError()).isEqualTo("read timed out");
        assertThat(notification.getNotificationRetry().getProcessingStartedAt()).isNull();
        verify(notificationRepository).save(notification);
    }

    @Test
    void 최대_재시도를_소진한_실패는_Dead_상태로_저장한다() {
        Notification notification = createProcessingNotification(3);
        when(notificationRepository.findClaimedForUpdate(REQUEST_ID, PROCESSING_ATTEMPT_ID)).thenReturn(Optional.of(notification));

        notificationResultService.complete(REQUEST_ID, PROCESSING_ATTEMPT_ID, NotificationSendResult.retryableFailure(503, "Mock API HTTP 503"));

        assertThat(notification.getStatus()).isEqualTo(NotificationStatus.DEAD);
        assertThat(notification.getNotificationRetry().getRetryCount()).isEqualTo(3);
        assertThat(notification.getNotificationRetry().getLastError()).isEqualTo("Mock API HTTP 503");
        assertThat(notification.getNotificationRetry().getProcessingStartedAt()).isNull();
        verify(notificationRepository).save(notification);
    }

    @Test
    void 오래된_시도의_성공_결과는_현재_상태에_반영하지_않는다() {
        when(notificationRepository.markAsSent(eq(REQUEST_ID), eq("attempt-a"), any(LocalDateTime.class))).thenReturn(false);
        when(notificationRepository.existsByRequestId(REQUEST_ID)).thenReturn(true);

        assertThat(notificationResultService.complete(REQUEST_ID, "attempt-a", NotificationSendResult.success(200))).isFalse();
    }

    @Test
    void 오래된_시도의_실패_결과는_현재_상태에_반영하지_않는다() {
        when(notificationRepository.findClaimedForUpdate(REQUEST_ID, "attempt-a")).thenReturn(Optional.empty());
        when(notificationRepository.existsByRequestId(REQUEST_ID)).thenReturn(true);

        assertThat(notificationResultService.complete(REQUEST_ID, "attempt-a", NotificationSendResult.permanentFailure(400, "old failure"))).isFalse();

        verify(notificationRepository, never()).save(any());
        verify(failureAnalysisEventPublisher, never()).publish(any());
    }

    private Notification createProcessingNotification(int retryCount) {
        return Notification.restore(1L, REQUEST_ID, "requester-1", "user@example.com", NotificationChannel.EMAIL, "결제 완료", "주문 결제가 완료되었습니다.", NotificationStatus.PROCESSING, LocalDateTime.of(2026, 11, 3, 11, 0), null, retryCount, retryCount > 0 ? "이전 실패" : null, retryCount > 0 ? LocalDateTime.of(2026, 11, 3, 11, 30) : null, null, LocalDateTime.of(2026, 11, 3, 11, 31), PROCESSING_ATTEMPT_ID, false);
    }
}
