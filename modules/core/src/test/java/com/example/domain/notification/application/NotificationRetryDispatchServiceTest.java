package com.example.domain.notification.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.domain.notification.application.port.out.NotificationEventPublisher;
import com.example.domain.notification.application.port.out.NotificationRepository;
import com.example.domain.notification.event.NotificationEvent;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class NotificationRetryDispatchServiceTest {

    @Mock
    private NotificationRepository notificationRepository;

    @Mock
    private NotificationEventPublisher eventPublisher;

    @InjectMocks
    private NotificationRetryDispatchService retryDispatchService;

    @Test
    void Retry_After가_만기된_알림을_조건부로_준비하고_재발행한다() {
        when(notificationRepository.findDueServerDirectedRetryRequestIds(any(), org.mockito.ArgumentMatchers.eq(100)))
                .thenReturn(List.of("request-1", "request-2"));
        when(notificationRepository.prepareServerDirectedRetryForDispatch(org.mockito.ArgumentMatchers.eq("request-1"), any())).thenReturn(true);
        when(notificationRepository.prepareServerDirectedRetryForDispatch(org.mockito.ArgumentMatchers.eq("request-2"), any())).thenReturn(false);

        int dispatchedCount = retryDispatchService.dispatch(100);

        assertThat(dispatchedCount).isEqualTo(1);
        verify(eventPublisher).publish(new NotificationEvent("request-1"));
        verify(eventPublisher, never()).publish(new NotificationEvent("request-2"));
    }

    @Test
    void 배치_크기는_0보다_커야한다() {
        assertThatThrownBy(() -> retryDispatchService.dispatch(0))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("batchSize는 0보다 커야 합니다.");
        verify(notificationRepository, never()).findDueServerDirectedRetryRequestIds(any(), any(Integer.class));
    }
}
