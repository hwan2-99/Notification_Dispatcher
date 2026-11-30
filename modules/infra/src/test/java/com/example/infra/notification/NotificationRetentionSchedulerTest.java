package com.example.infra.notification;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.domain.notification.application.NotificationRetentionService;
import com.example.domain.notification.application.NotificationRetentionService.RetentionResult;
import com.example.infra.config.NotificationRetentionProperties;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class NotificationRetentionSchedulerTest {

    @Mock
    private NotificationRetentionService notificationRetentionService;

    @Mock
    private NotificationRetentionProperties properties;

    @InjectMocks
    private NotificationRetentionScheduler notificationRetentionScheduler;

    @Test
    void 스케줄이_실행되면_보관_기간이_지난_알림_정리를_요청한다() {
        Duration retentionPeriod = Duration.ofDays(90);
        when(properties.retentionPeriod()).thenReturn(retentionPeriod);
        when(properties.batchSize()).thenReturn(1000);
        when(properties.maxBatchesPerRun()).thenReturn(10);
        when(notificationRetentionService.purge(retentionPeriod, 1000)).thenReturn(new RetentionResult(1, 1));

        notificationRetentionScheduler.purge();

        verify(notificationRetentionService).purge(retentionPeriod, 1000);
    }
}
