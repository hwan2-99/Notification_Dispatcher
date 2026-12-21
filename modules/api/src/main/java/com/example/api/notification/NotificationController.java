package com.example.api.notification;

import com.example.api.notification.dto.FailureAnalysisResponse;
import com.example.api.notification.dto.NotificationPageResponse;
import com.example.api.notification.dto.NotificationRequest;
import com.example.api.notification.dto.NotificationResponse;
import com.example.domain.notification.application.NotificationPageResult;
import com.example.domain.notification.application.NotificationResult;
import com.example.domain.notification.application.port.in.GetDeadNotificationsUseCase;
import com.example.domain.notification.application.port.in.GetFailureAnalysisUseCase;
import com.example.domain.notification.application.port.in.GetNotificationUseCase;
import com.example.domain.notification.application.port.in.RegisterNotificationUseCase;
import com.example.domain.notification.application.port.in.RetryDeadNotificationUseCase;
import com.example.domain.notification.entity.NotificationStatus;
import com.example.global.response.ApiResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/notifications")
@RequiredArgsConstructor
public class NotificationController {

    private final RegisterNotificationUseCase registerNotificationUseCase;
    private final GetNotificationUseCase getNotificationUseCase;
    private final GetDeadNotificationsUseCase getDeadNotificationsUseCase;
    private final RetryDeadNotificationUseCase retryDeadNotificationUseCase;
    private final GetFailureAnalysisUseCase getFailureAnalysisUseCase;

    @PostMapping
    @ResponseStatus(HttpStatus.ACCEPTED)
    public ApiResponse<NotificationResponse> register(@Valid @RequestBody NotificationRequest request) {
        NotificationResult result = registerNotificationUseCase.register(request.toCommand());
        return ApiResponse.ok("알림 발송 요청이 등록되었습니다.", NotificationResponse.from(result));
    }

    @GetMapping("/requests/{requestId}")
    public ApiResponse<NotificationResponse> getByRequestId(@PathVariable String requestId) {
        NotificationResult result = getNotificationUseCase.getByRequestId(requestId);
        return ApiResponse.ok(NotificationResponse.from(result));
    }

    @GetMapping("/requests/{requestId}/analysis")
    public ApiResponse<FailureAnalysisResponse> getFailureAnalysis(@PathVariable String requestId) {
        return ApiResponse.ok(FailureAnalysisResponse.from(getFailureAnalysisUseCase.getLatest(requestId)));
    }

    @GetMapping(params = "status")
    public ApiResponse<NotificationPageResponse> getByStatus(
            @RequestParam NotificationStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        if (status != NotificationStatus.DEAD) {
            throw new IllegalArgumentException("현재 DEAD 상태 조회만 지원합니다.");
        }
        NotificationPageResult result = getDeadNotificationsUseCase.getDeadNotifications(page, size);
        return ApiResponse.ok(NotificationPageResponse.from(result));
    }

    @PostMapping("/requests/{requestId}/retry")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public ApiResponse<NotificationResponse> retryDeadNotification(@PathVariable String requestId) {
        NotificationResult result = retryDeadNotificationUseCase.retryDeadNotification(requestId);
        return ApiResponse.ok("알림 수동 재처리 요청이 등록되었습니다.", NotificationResponse.from(result));
    }
}
