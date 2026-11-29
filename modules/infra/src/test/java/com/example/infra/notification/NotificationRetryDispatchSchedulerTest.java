package com.example.infra.notification;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.domain.notification.application.NotificationRetryDispatchService;
import com.example.infra.config.NotificationRetryDispatchProperties;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class NotificationRetryDispatchSchedulerTest {

    @Mock
    private NotificationRetryDispatchService retryDispatchService;

    @Mock
    private NotificationRetryDispatchProperties properties;

    @InjectMocks
    private NotificationRetryDispatchScheduler retryDispatchScheduler;

    @Test
    void 스케줄이_실행되면_Retry_After_만기_알림을_재발행한다() {
        when(properties.batchSize()).thenReturn(100);
        when(retryDispatchService.dispatch(100)).thenReturn(1);

        retryDispatchScheduler.dispatch();

        verify(retryDispatchService).dispatch(100);
    }
}
