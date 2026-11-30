package com.example.domain.notification.application;

import java.util.List;

public record NotificationHistoryResult(
        List<NotificationHistoryItem> content,
        NotificationCursor nextCursor,
        boolean hasNext,
        int size
) {

    public NotificationHistoryResult {
        content = List.copyOf(content);
    }
}
