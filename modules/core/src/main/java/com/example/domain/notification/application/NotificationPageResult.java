package com.example.domain.notification.application;

import java.util.List;

public record NotificationPageResult(
        List<NotificationResult> content,
        int page,
        int size,
        long totalElements,
        int totalPages
) {

    public NotificationPageResult {
        content = List.copyOf(content);
    }
}
