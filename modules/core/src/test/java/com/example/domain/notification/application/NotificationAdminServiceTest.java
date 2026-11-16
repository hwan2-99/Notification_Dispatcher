package com.example.domain.notification.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.domain.notification.application.port.out.NotificationEventPublisher;
import com.example.domain.notification.application.port.out.NotificationRepository;
import com.example.domain.notification.entity.Notification;
import com.example.domain.notification.entity.NotificationChannel;
import com.example.domain.notification.entity.NotificationStatus;
import com.example.domain.notification.event.NotificationEvent;
import com.example.global.exception.BusinessException;
import com.example.global.exception.ErrorCode;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class NotificationAdminServiceTest {

    private static final String REQUEST_ID = "order-1001-payment-completed";

    @Mock
    private NotificationRepository notificationRepository;

    @Mock
    private NotificationEventPublisher eventPublisher;

    @InjectMocks
    private NotificationAdminService notificationAdminService;

    @Test
    void DEAD_알림을_페이지로_조회할_수_있다() {
        Notification deadNotification = restoreNotification(NotificationStatus.DEAD, 3, "Mock API 503");
        when(notificationRepository.findByStatus(NotificationStatus.DEAD, 0, 20)).thenReturn(List.of(deadNotification));
        when(notificationRepository.countByStatus(NotificationStatus.DEAD)).thenReturn(21L);

        NotificationPageResult result = notificationAdminService.getDeadNotifications(0, 20);

        assertThat(result.content()).hasSize(1);
        assertThat(result.content().getFirst().status()).isEqualTo(NotificationStatus.DEAD);
        assertThat(result.page()).isZero();
        assertThat(result.size()).isEqualTo(20);
        assertThat(result.totalElements()).isEqualTo(21);
        assertThat(result.totalPages()).isEqualTo(2);
    }

    @Test
    void 잘못된_페이지_조건으로_DEAD_알림을_조회할_수_없다() {
        assertThatThrownBy(() -> notificationAdminService.getDeadNotifications(-1, 20))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("page는 0 이상이어야 합니다.");
        assertThatThrownBy(() -> notificationAdminService.getDeadNotifications(0, 101))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("size는 1 이상 100 이하여야 합니다.");
    }

    @Test
    void DEAD_알림을_초기화하고_재처리_이벤트를_발행한다() {
        Notification pendingNotification = restoreNotification(NotificationStatus.PENDING, 0, null);
        when(notificationRepository.resetDeadForRetry(REQUEST_ID)).thenReturn(true);
        when(notificationRepository.findByRequestId(REQUEST_ID)).thenReturn(Optional.of(pendingNotification));

        NotificationResult result = notificationAdminService.retryDeadNotification(REQUEST_ID);

        assertThat(result.status()).isEqualTo(NotificationStatus.PENDING);
        assertThat(result.retryCount()).isZero();
        assertThat(result.lastError()).isNull();
        verify(eventPublisher).publish(new NotificationEvent(REQUEST_ID));
    }

    @Test
    void 존재하지_않는_알림은_수동_재처리할_수_없다() {
        when(notificationRepository.resetDeadForRetry(REQUEST_ID)).thenReturn(false);
        when(notificationRepository.findByRequestId(REQUEST_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> notificationAdminService.retryDeadNotification(REQUEST_ID))
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.NOTIFICATION_NOT_FOUND));
        verify(eventPublisher, never()).publish(new NotificationEvent(REQUEST_ID));
    }

    @Test
    void DEAD가_아닌_알림은_수동_재처리할_수_없다() {
        Notification pendingNotification = restoreNotification(NotificationStatus.PENDING, 0, null);
        when(notificationRepository.resetDeadForRetry(REQUEST_ID)).thenReturn(false);
        when(notificationRepository.findByRequestId(REQUEST_ID)).thenReturn(Optional.of(pendingNotification));

        assertThatThrownBy(() -> notificationAdminService.retryDeadNotification(REQUEST_ID))
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.NOTIFICATION_NOT_RETRYABLE));
        verify(eventPublisher, never()).publish(new NotificationEvent(REQUEST_ID));
    }

    private Notification restoreNotification(NotificationStatus status, int retryCount, String lastError) {
        LocalDateTime attemptedAt = lastError == null ? null : LocalDateTime.of(2026, 11, 16, 12, 10);
        return Notification.restore(
                1L,
                REQUEST_ID,
                "user@example.com",
                NotificationChannel.EMAIL,
                "결제 완료",
                "주문 결제가 완료되었습니다.",
                status,
                LocalDateTime.of(2026, 11, 16, 12, 0),
                null,
                retryCount,
                lastError,
                attemptedAt,
                null
        );
    }
}
