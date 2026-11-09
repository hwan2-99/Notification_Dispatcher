package com.example.api.notification;

import com.example.api.notification.dto.NotificationRequest;
import com.example.api.notification.dto.NotificationResponse;
import com.example.domain.notification.application.NotificationResult;
import com.example.domain.notification.application.port.in.GetNotificationUseCase;
import com.example.domain.notification.application.port.in.RegisterNotificationUseCase;
import com.example.global.response.ApiResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/notifications")
@RequiredArgsConstructor
public class NotificationController {

    private final RegisterNotificationUseCase registerNotificationUseCase;
    private final GetNotificationUseCase getNotificationUseCase;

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
}
