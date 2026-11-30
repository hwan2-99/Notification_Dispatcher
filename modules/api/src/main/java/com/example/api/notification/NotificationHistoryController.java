package com.example.api.notification;

import com.example.api.notification.dto.NotificationHistoryResponse;
import com.example.domain.notification.application.NotificationCursor;
import com.example.domain.notification.application.DeliveryResult;
import com.example.domain.notification.application.NotificationHistoryResult;
import com.example.domain.notification.application.port.in.GetNotificationHistoryUseCase;
import com.example.global.response.ApiResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/requesters/{requesterId}/notifications")
@RequiredArgsConstructor
public class NotificationHistoryController {

    private final GetNotificationHistoryUseCase getNotificationHistoryUseCase;
    private final NotificationCursorCodec cursorCodec;

    @GetMapping
    public ApiResponse<NotificationHistoryResponse> getHistory(
            @PathVariable String requesterId,
            @RequestParam(required = false) DeliveryResult deliveryResult,
            @RequestParam(required = false) String cursor,
            @RequestParam(defaultValue = "20") int size
    ) {
        NotificationCursor decodedCursor = cursorCodec.decode(cursor);
        NotificationHistoryResult result = getNotificationHistoryUseCase.getHistory(requesterId, deliveryResult, decodedCursor, size);
        return ApiResponse.ok(NotificationHistoryResponse.from(result, cursorCodec));
    }
}
