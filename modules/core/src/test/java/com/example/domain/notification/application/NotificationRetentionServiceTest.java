package com.example.domain.notification.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.domain.notification.application.NotificationRetentionService.RetentionResult;
import com.example.domain.notification.application.port.out.NotificationOutboxRepository;
import com.example.domain.notification.application.port.out.NotificationRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class NotificationRetentionServiceTest {

    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-11-30T03:00:00Z"),
            ZoneId.of("Asia/Seoul")
    );

    @Mock
    private NotificationRepository notificationRepository;

    @Mock
    private NotificationOutboxRepository outboxRepository;

    private NotificationRetentionService notificationRetentionService;

    @BeforeEach
    void setUp() {
        notificationRetentionService = new NotificationRetentionService(notificationRepository, outboxRepository, CLOCK);
    }

    @Test
    void 보관_기간이_지난_종료_알림과_Outbox를_함께_삭제한다() {
        LocalDateTime cutoff = LocalDateTime.of(2026, 9, 1, 12, 0);
        List<String> requestIds = List.of("request-1", "request-2");
        when(notificationRepository.findPurgeableRequestIds(cutoff, 1000)).thenReturn(requestIds);
        when(outboxRepository.deleteByRequestIds(requestIds)).thenReturn(2);
        when(notificationRepository.deletePurgeableByRequestIds(requestIds, cutoff)).thenReturn(2);

        RetentionResult result = notificationRetentionService.purge(Duration.ofDays(90), 1000);

        assertThat(result).isEqualTo(new RetentionResult(2, 2));
    }

    @Test
    void 삭제할_알림이_없으면_Outbox_삭제를_요청하지_않는다() {
        LocalDateTime cutoff = LocalDateTime.of(2026, 9, 1, 12, 0);
        when(notificationRepository.findPurgeableRequestIds(cutoff, 1000)).thenReturn(List.of());

        assertThat(notificationRetentionService.purge(Duration.ofDays(90), 1000))
                .isEqualTo(new RetentionResult(0, 0));
        verify(outboxRepository, never()).deleteByRequestIds(org.mockito.ArgumentMatchers.anyList());
    }

    @Test
    void 알림_삭제_건수가_조회_건수와_다르면_실패한다() {
        LocalDateTime cutoff = LocalDateTime.of(2026, 9, 1, 12, 0);
        List<String> requestIds = List.of("request-1", "request-2");
        when(notificationRepository.findPurgeableRequestIds(cutoff, 1000)).thenReturn(requestIds);
        when(outboxRepository.deleteByRequestIds(requestIds)).thenReturn(2);
        when(notificationRepository.deletePurgeableByRequestIds(requestIds, cutoff)).thenReturn(1);

        assertThatThrownBy(() -> notificationRetentionService.purge(Duration.ofDays(90), 1000))
                .isInstanceOf(IllegalStateException.class);
    }
}
