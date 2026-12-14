package com.example.api.notification.dto;

import com.example.api.notification.NotificationCursorCodec;
import com.example.domain.notification.application.NotificationHistoryResult;
import java.util.List;

public record NotificationHistoryResponse(
        List<NotificationHistoryItemResponse> content,
        String nextCursor,
        boolean hasNext,
        int size
) {

    public NotificationHistoryResponse {
        content = List.copyOf(content);
    }

    public static NotificationHistoryResponse from(NotificationHistoryResult result, NotificationCursorCodec cursorCodec) {
        List<NotificationHistoryItemResponse> content = result.content().stream()
                .map(NotificationHistoryItemResponse::from)
                .toList();
        return new NotificationHistoryResponse(
                content,
                cursorCodec.encode(result.nextCursor()),
                result.hasNext(),
                result.size()
        );
    }
}
