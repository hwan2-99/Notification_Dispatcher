package com.example.api.notification.dto;

import com.example.domain.notification.application.RegisterNotificationCommand;
import com.example.domain.notification.entity.NotificationChannel;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record NotificationRequest(
        @NotBlank(message = "requestId는 필수입니다.")
        @Size(max = 100, message = "requestId는 100자 이하여야 합니다.")
        String requestId,

        @NotBlank(message = "requesterId는 필수입니다.")
        @Size(max = 100, message = "requesterId는 100자 이하여야 합니다.")
        String requesterId,

        @NotBlank(message = "recipient는 필수입니다.")
        @Size(max = 255, message = "recipient는 255자 이하여야 합니다.")
        String recipient,

        @NotNull(message = "channel은 필수입니다.")
        NotificationChannel channel,

        @Size(max = 200, message = "title은 200자 이하여야 합니다.")
        String title,

        @NotBlank(message = "content는 필수입니다.")
        @Size(max = 2_000, message = "content는 2000자 이하여야 합니다.")
        String content
) {

    public RegisterNotificationCommand toCommand() {
        return new RegisterNotificationCommand(requestId, requesterId, recipient, channel, title, content);
    }
}
