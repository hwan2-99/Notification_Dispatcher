package com.example.domain.notification.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.domain.notification.application.port.out.NotificationRepository;
import com.example.domain.notification.entity.Notification;
import com.example.domain.notification.entity.NotificationChannel;
import com.example.domain.notification.entity.NotificationStatus;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class NotificationHistoryServiceTest {

    @Mock
    private NotificationRepository notificationRepository;

    private NotificationHistoryService notificationHistoryService;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(Instant.parse("2026-11-30T03:00:00Z"), ZoneId.of("Asia/Seoul"));
        notificationHistoryService = new NotificationHistoryService(notificationRepository, clock);
    }

    @Test
    void 오늘을_포함한_최근_7일을_조회하고_반환한_마지막_알림으로_cursor를_만든다() {
        LocalDateTime from = LocalDateTime.of(2026, 11, 24, 0, 0);
        LocalDateTime toExclusive = LocalDateTime.of(2026, 12, 1, 0, 0);
        List<Notification> fetched = List.of(
                notification(3L, "request-3", LocalDateTime.of(2026, 11, 30, 10, 0)),
                notification(2L, "request-2", LocalDateTime.of(2026, 11, 29, 10, 0)),
                notification(1L, "request-1", LocalDateTime.of(2026, 11, 28, 10, 0))
        );
        when(notificationRepository.findRecentByRequester("requester-1", from, toExclusive, List.of(), null, 3))
                .thenReturn(fetched);

        NotificationHistoryResult result = notificationHistoryService.getHistory("requester-1", null, null, 2);

        assertThat(result.content()).extracting(NotificationHistoryItem::requestId)
                .containsExactly("request-3", "request-2");
        assertThat(result.hasNext()).isTrue();
        assertThat(result.nextCursor()).isEqualTo(new NotificationCursor(
                LocalDate.of(2026, 11, 30),
                LocalDateTime.of(2026, 11, 29, 10, 0),
                2L
        ));
        verify(notificationRepository).findRecentByRequester("requester-1", from, toExclusive, List.of(), null, 3);
    }

    @Test
    void SENT_상태는_SUCCESS_발송_결과로_반환한다() {
        Notification sent = Notification.restore(
                1L,
                "request-1",
                "requester-1",
                "user@example.com",
                NotificationChannel.EMAIL,
                "제목",
                "내용",
                NotificationStatus.SENT,
                LocalDateTime.of(2026, 11, 30, 10, 0),
                LocalDateTime.of(2026, 11, 30, 10, 1)
        );
        when(notificationRepository.findRecentByRequester(
                "requester-1",
                LocalDateTime.of(2026, 11, 24, 0, 0),
                LocalDateTime.of(2026, 12, 1, 0, 0),
                List.of(NotificationStatus.SENT),
                null,
                21
        )).thenReturn(List.of(sent));

        NotificationHistoryResult result = notificationHistoryService.getHistory(
                "requester-1", DeliveryResult.SUCCESS, null, 20
        );

        assertThat(result.content()).singleElement()
                .extracting(NotificationHistoryItem::deliveryResult)
                .isEqualTo(DeliveryResult.SUCCESS);
        assertThat(result.hasNext()).isFalse();
        assertThat(result.nextCursor()).isNull();
    }

    private Notification notification(Long id, String requestId, LocalDateTime requestedAt) {
        return Notification.restore(
                id,
                requestId,
                "requester-1",
                "user@example.com",
                NotificationChannel.EMAIL,
                "제목",
                "내용",
                NotificationStatus.PENDING,
                requestedAt,
                null
        );
    }
}
