package com.example.infra.notification;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.when;

import com.example.domain.notification.application.NotificationRetentionService;
import com.example.domain.notification.application.NotificationRetentionService.RetentionBacklog;
import com.example.domain.notification.application.NotificationRetentionService.RetentionResult;
import com.example.infra.config.NotificationRetentionProperties;
import java.time.Duration;
import java.time.LocalDateTime;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

@ExtendWith({MockitoExtension.class, OutputCaptureExtension.class})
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
        when(notificationRetentionService.inspect(retentionPeriod)).thenReturn(RetentionBacklog.empty());

        notificationRetentionScheduler.purge();

        verify(notificationRetentionService).purge(retentionPeriod, 1000);
        verify(notificationRetentionService).inspect(retentionPeriod);
    }

    @Test
    void 실행_한도를_모두_사용하고_적체가_남으면_경고한다(CapturedOutput output) {
        Duration retentionPeriod = Duration.ofDays(90);
        when(properties.retentionPeriod()).thenReturn(retentionPeriod);
        when(properties.batchSize()).thenReturn(1000);
        when(properties.maxBatchesPerRun()).thenReturn(2);
        when(notificationRetentionService.purge(retentionPeriod, 1000)).thenReturn(new RetentionResult(1000, 1000));
        when(notificationRetentionService.inspect(retentionPeriod)).thenReturn(new RetentionBacklog(
                3_000,
                LocalDateTime.of(2026, 8, 1, 12, 0),
                Duration.ofDays(31)
        ));

        notificationRetentionScheduler.purge();

        verify(notificationRetentionService, times(2)).purge(retentionPeriod, 1000);
        Assertions.assertThat(output.getOut())
                .contains("remainingNotificationCount=3000")
                .contains("capacityExhausted=true");
    }
}
