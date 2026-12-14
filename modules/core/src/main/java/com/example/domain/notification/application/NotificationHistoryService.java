package com.example.domain.notification.application;

import com.example.domain.notification.application.port.in.GetNotificationHistoryUseCase;
import com.example.domain.notification.application.port.out.NotificationRepository;
import com.example.domain.notification.entity.Notification;
import com.example.domain.notification.entity.NotificationStatus;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class NotificationHistoryService implements GetNotificationHistoryUseCase {

    private static final int MAX_PAGE_SIZE = 100;

    private final NotificationRepository notificationRepository;
    private final Clock clock;

    @Override
    @Transactional(readOnly = true)
    public NotificationHistoryResult getHistory(
            String requesterId,
            DeliveryResult deliveryResult,
            NotificationCursor cursor,
            int size
    ) {
        validate(requesterId, size);
        LocalDate baseDate = cursor == null ? LocalDate.now(clock) : cursor.baseDate();
        LocalDateTime from = baseDate.minusDays(6).atStartOfDay();
        LocalDateTime toExclusive = baseDate.plusDays(1).atStartOfDay();
        validateCursor(cursor, from, toExclusive);

        List<Notification> fetched = notificationRepository.findRecentByRequester(
                requesterId,
                from,
                toExclusive,
                statuses(deliveryResult),
                cursor,
                size + 1
        );
        boolean hasNext = fetched.size() > size;
        List<Notification> page = hasNext ? fetched.subList(0, size) : fetched;
        List<NotificationHistoryItem> content = page.stream()
                .map(NotificationHistoryItem::from)
                .toList();
        NotificationCursor nextCursor = hasNext ? nextCursor(baseDate, content) : null;
        return new NotificationHistoryResult(content, nextCursor, hasNext, size);
    }

    private List<NotificationStatus> statuses(DeliveryResult deliveryResult) {
        return deliveryResult == null ? List.of() : deliveryResult.statuses();
    }

    private void validate(String requesterId, int size) {
        if (requesterId == null || requesterId.isBlank()) {
            throw new IllegalArgumentException("requesterId는 필수입니다.");
        }
        if (size <= 0 || size > MAX_PAGE_SIZE) {
            throw new IllegalArgumentException("size는 1 이상 100 이하여야 합니다.");
        }
    }

    private void validateCursor(NotificationCursor cursor, LocalDateTime from, LocalDateTime toExclusive) {
        if (cursor == null) {
            return;
        }
        if (cursor.lastRequestedAt().isBefore(from) || !cursor.lastRequestedAt().isBefore(toExclusive)) {
            throw new IllegalArgumentException("cursor가 최근 7일 조회 범위를 벗어났습니다.");
        }
    }

    private NotificationCursor nextCursor(LocalDate baseDate, List<NotificationHistoryItem> content) {
        NotificationHistoryItem last = content.get(content.size() - 1);
        return new NotificationCursor(baseDate, last.requestedAt(), last.id());
    }
}
