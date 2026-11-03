package com.example.domain.notification.controller;

import com.example.common.response.ApiResponse;
import com.example.domain.notification.dto.request.NotificationRequest;
import com.example.domain.notification.dto.response.NotificationResponse;
import com.example.domain.notification.service.NotificationService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/notifications")
@RequiredArgsConstructor
public class NotificationController {

    private final NotificationService notificationService;

    @PostMapping
    @ResponseStatus(HttpStatus.ACCEPTED)
    public ApiResponse<NotificationResponse> register(@Valid @RequestBody NotificationRequest request) {
        NotificationResponse response = notificationService.register(request);
        return ApiResponse.ok("알림 발송 요청이 등록되었습니다.", response);
    }
}
