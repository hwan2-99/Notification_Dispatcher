package com.example.infra.notification.dto;

public record MockSendResponse(
        String result,
        String requestId,
        String channelType,
        String processedAt,
        long latencyMs
) {
}
