package com.example.infra.notification;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.domain.notification.application.NotificationRecoveryService;
import com.example.domain.notification.application.NotificationRecoveryService.RecoveryResult;
import com.example.infra.config.NotificationRecoveryProperties;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class NotificationRecoverySchedulerTest {

    @Mock
    private NotificationRecoveryService notificationRecoveryService;

    @Mock
    private NotificationRecoveryProperties properties;

    @InjectMocks
    private NotificationRecoveryScheduler notificationRecoveryScheduler;

    @Test
    void 스케줄이_실행되면_오래된_알림_복구를_요청한다() {
        Duration processingTimeout = Duration.ofSeconds(30);
        when(properties.processingTimeout()).thenReturn(processingTimeout);
        when(properties.batchSize()).thenReturn(100);
        when(notificationRecoveryService.recover(processingTimeout, 100)).thenReturn(new RecoveryResult(1, 1));

        notificationRecoveryScheduler.recover();

        verify(notificationRecoveryService).recover(processingTimeout, 100);
    }
}
