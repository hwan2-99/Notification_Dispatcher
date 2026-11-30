package com.example.domain.notification.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

import com.example.domain.notification.application.port.out.NotificationRepository;
import com.example.domain.notification.entity.Notification;
import com.example.domain.notification.entity.NotificationChannel;
import com.example.domain.notification.entity.NotificationStatus;
import com.example.global.exception.BusinessException;
import com.example.global.exception.ErrorCode;
import java.time.LocalDateTime;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class NotificationClaimServiceTest {

    private static final String REQUEST_ID = "order-1001-payment-completed";

    @Mock
    private NotificationRepository notificationRepository;

    @InjectMocks
    private NotificationClaimService notificationClaimService;

    @Test
    void 대기_중인_알림의_발송_권한을_선점할_수_있다() {
        Notification processingNotification = createProcessingNotification();
        when(notificationRepository.claimForSending(eq(REQUEST_ID), any(String.class), any(LocalDateTime.class))).thenReturn(true);
        when(notificationRepository.findByRequestId(REQUEST_ID)).thenReturn(Optional.of(processingNotification));

        Optional<ClaimedNotification> claimedNotification = notificationClaimService.claim(REQUEST_ID);

        assertThat(claimedNotification.orElseThrow().notification()).isEqualTo(processingNotification);
        assertThat(claimedNotification.orElseThrow().processingAttemptId()).isNotBlank();
        assertThat(claimedNotification.orElseThrow().notification().getStatus()).isEqualTo(NotificationStatus.PROCESSING);
    }

    @Test
    void 다른_소비자가_선점한_알림은_다시_선점하지_않는다() {
        when(notificationRepository.claimForSending(eq(REQUEST_ID), any(String.class), any(LocalDateTime.class))).thenReturn(false);
        when(notificationRepository.findByRequestId(REQUEST_ID)).thenReturn(Optional.of(createProcessingNotification()));

        Optional<ClaimedNotification> claimedNotification = notificationClaimService.claim(REQUEST_ID);

        assertThat(claimedNotification).isEmpty();
    }

    @Test
    void 등록되지_않은_알림은_선점할_수_없다() {
        when(notificationRepository.claimForSending(eq(REQUEST_ID), any(String.class), any(LocalDateTime.class))).thenReturn(false);
        when(notificationRepository.findByRequestId(REQUEST_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> notificationClaimService.claim(REQUEST_ID))
                .isInstanceOfSatisfying(BusinessException.class, exception -> assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.NOTIFICATION_NOT_FOUND));
    }

    private Notification createProcessingNotification() {
        return Notification.restore(1L, REQUEST_ID, "requester-1", "user@example.com", NotificationChannel.EMAIL, "결제 완료", "주문 결제가 완료되었습니다.", NotificationStatus.PROCESSING, LocalDateTime.of(2026, 11, 3, 11, 0), null, 0, null, null, null, LocalDateTime.of(2026, 11, 3, 11, 1));
    }
}
