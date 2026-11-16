package com.example.domain.notification.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.domain.notification.application.NotificationRecoveryService.RecoveryResult;
import com.example.domain.notification.application.port.out.NotificationEventPublisher;
import com.example.domain.notification.application.port.out.NotificationRepository;
import com.example.domain.notification.event.NotificationEvent;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class NotificationRecoveryServiceTest {

    @Mock
    private NotificationRepository notificationRepository;

    @Mock
    private NotificationEventPublisher eventPublisher;

    @InjectMocks
    private NotificationRecoveryService notificationRecoveryService;

    @Test
    void 오래된_처리_중_알림을_복구하고_재시도_이벤트를_발행한다() {
        when(notificationRepository.recoverStaleProcessing(any(LocalDateTime.class), any(LocalDateTime.class), any(String.class))).thenReturn(1);
        when(notificationRepository.findRecoverableRequestIds(any(LocalDateTime.class), any(LocalDateTime.class), eq(100))).thenReturn(List.of("request-1", "request-2"));
        ArgumentCaptor<NotificationEvent> eventCaptor = ArgumentCaptor.forClass(NotificationEvent.class);

        RecoveryResult result = notificationRecoveryService.recover(Duration.ofSeconds(30), 100);

        assertThat(result.recoveredCount()).isEqualTo(1);
        assertThat(result.publishedCount()).isEqualTo(2);
        verify(eventPublisher, org.mockito.Mockito.times(2)).publish(eventCaptor.capture());
        assertThat(eventCaptor.getAllValues()).extracting(NotificationEvent::requestId).containsExactly("request-1", "request-2");
    }

    @Test
    void 처리_제한시간은_0보다_커야한다() {
        assertThatThrownBy(() -> notificationRecoveryService.recover(Duration.ZERO, 100))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("processingTimeout은 0보다 커야 합니다.");
    }

    @Test
    void 복구_배치_크기는_0보다_커야한다() {
        assertThatThrownBy(() -> notificationRecoveryService.recover(Duration.ofSeconds(30), 0))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("batchSize는 0보다 커야 합니다.");
    }
}
