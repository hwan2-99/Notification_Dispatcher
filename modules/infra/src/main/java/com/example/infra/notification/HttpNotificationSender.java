package com.example.infra.notification;

import com.example.domain.notification.application.port.out.NotificationSender;
import com.example.domain.notification.application.port.out.NotificationSendResult;
import com.example.domain.notification.entity.Notification;
import com.example.infra.notification.dto.MockSendRequest;
import com.example.infra.notification.dto.MockSendResponse;
import java.net.ConnectException;
import java.net.NoRouteToHostException;
import java.net.UnknownHostException;
import java.net.http.HttpConnectTimeoutException;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

@Slf4j
@Component
@RequiredArgsConstructor
public class HttpNotificationSender implements NotificationSender {

    private final RestClient notificationSenderRestClient;

    @Override
    public NotificationSendResult send(Notification notification) {
        long startedAt = System.nanoTime();

        try {
            ResponseEntity<MockSendResponse> responseEntity = notificationSenderRestClient.post()
                    .uri("/mock/send")
                    .body(MockSendRequest.from(notification))
                    .retrieve()
                    .toEntity(MockSendResponse.class);
            MockSendResponse response = responseEntity.getBody();
            int statusCode = responseEntity.getStatusCode().value();
            if (!isValidResponse(notification, response)) {
                String errorMessage = "Mock 발송 API 응답이 올바르지 않습니다. requestId=" + notification.getRequestId();
                log.warn("Mock 알림 발송 응답 검증 실패. requestId={}, channel={}, httpStatus={}, elapsedMs={}", notification.getRequestId(), notification.getChannel(), statusCode, elapsedMillis(startedAt));
                return NotificationSendResult.permanentFailure(statusCode, errorMessage);
            }
            log.info("Mock 알림 발송 성공. requestId={}, channel={}, httpStatus={}, elapsedMs={}", notification.getRequestId(), notification.getChannel(), statusCode, elapsedMillis(startedAt));
            return NotificationSendResult.success(statusCode);
        } catch (RestClientResponseException exception) {
            int statusCode = exception.getStatusCode().value();
            String errorMessage = buildHttpErrorMessage(exception);
            log.warn("Mock 알림 발송 HTTP 실패. requestId={}, channel={}, httpStatus={}, elapsedMs={}", notification.getRequestId(), notification.getChannel(), statusCode, elapsedMillis(startedAt), exception);
            if (statusCode == 429 || exception.getStatusCode().is5xxServerError()) {
                return NotificationSendResult.retryableFailure(statusCode, errorMessage);
            }
            return NotificationSendResult.permanentFailure(statusCode, errorMessage);
        } catch (ResourceAccessException exception) {
            log.warn("Mock 알림 발송 연결 또는 응답 대기 실패. requestId={}, channel={}, elapsedMs={}", notification.getRequestId(), notification.getChannel(), elapsedMillis(startedAt), exception);
            String errorMessage = exceptionMessage(exception, "Mock API 연결 또는 응답 대기 실패");
            if (isConnectionFailure(exception)) {
                return NotificationSendResult.retryableFailure(null, errorMessage);
            }
            return NotificationSendResult.deliveryUnknown(errorMessage);
        } catch (RestClientException exception) {
            log.warn("Mock 알림 발송 응답 처리 실패. requestId={}, channel={}, elapsedMs={}", notification.getRequestId(), notification.getChannel(), elapsedMillis(startedAt), exception);
            return NotificationSendResult.permanentFailure(null, exceptionMessage(exception, "Mock API 응답 처리 실패"));
        }
    }

    private boolean isValidResponse(Notification notification, MockSendResponse response) {
        return response != null && "SUCCESS".equals(response.result()) && Objects.equals(notification.getRequestId(), response.requestId());
    }

    private String buildHttpErrorMessage(RestClientResponseException exception) {
        String responseBody = exception.getResponseBodyAsString();
        return responseBody.isBlank() ? "Mock API HTTP " + exception.getStatusCode().value() : "Mock API HTTP " + exception.getStatusCode().value() + ": " + responseBody;
    }

    private String exceptionMessage(Exception exception, String fallbackMessage) {
        return exception.getMessage() == null || exception.getMessage().isBlank() ? fallbackMessage : exception.getMessage();
    }

    private boolean isConnectionFailure(Throwable throwable) {
        Throwable cause = throwable;
        while (cause != null) {
            if (cause instanceof HttpConnectTimeoutException || cause instanceof ConnectException || cause instanceof UnknownHostException || cause instanceof NoRouteToHostException) {
                return true;
            }
            cause = cause.getCause();
        }

        String message = throwable.getMessage();
        if (message == null) {
            return false;
        }
        String normalizedMessage = message.toLowerCase();
        return normalizedMessage.contains("connection refused") || normalizedMessage.contains("connect timed out") || normalizedMessage.contains("unknown host") || normalizedMessage.contains("unresolved");
    }

    private long elapsedMillis(long startedAt) {
        return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAt);
    }
}
