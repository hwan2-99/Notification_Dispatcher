package com.example.api.notification.dto;

import com.example.domain.notification.application.NotificationPageResult;
import java.util.List;

public record NotificationPageResponse(
        List<NotificationResponse> content,
        int page,
        int size,
        long totalElements,
        int totalPages
) {

    public NotificationPageResponse {
        content = List.copyOf(content);
    }

    public static NotificationPageResponse from(NotificationPageResult result) {
        List<NotificationResponse> content = result.content().stream()
                .map(NotificationResponse::from)
                .toList();
        return new NotificationPageResponse(content, result.page(), result.size(), result.totalElements(), result.totalPages());
    }
}
