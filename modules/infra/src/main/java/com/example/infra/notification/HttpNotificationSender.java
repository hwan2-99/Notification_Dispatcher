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
import java.time.Clock;
import java.time.Duration;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

@Slf4j
@Component
public class HttpNotificationSender implements NotificationSender {

    private final RestClient notificationSenderRestClient;
    private final ProviderCallGate providerCallGate;
    private final Clock clock;

    @Autowired
    public HttpNotificationSender(RestClient notificationSenderRestClient, ProviderCallGate providerCallGate) {
        this(notificationSenderRestClient, providerCallGate, Clock.systemUTC());
    }

    HttpNotificationSender(RestClient notificationSenderRestClient, ProviderCallGate providerCallGate, Clock clock) {
        this.notificationSenderRestClient = notificationSenderRestClient;
        this.providerCallGate = providerCallGate;
        this.clock = clock;
    }

    @Override
    public NotificationSendResult send(Notification notification) {
        long startedAt = System.nanoTime();

        try (ProviderCallGate.Permit ignored = providerCallGate.acquire()) {
            ResponseEntity<MockSendResponse> responseEntity = notificationSenderRestClient.post()
                    .uri("/mock/send")
                    .header("Idempotency-Key", notification.getRequestId())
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
            log.debug("Mock 알림 발송 성공. requestId={}, channel={}, httpStatus={}, elapsedMs={}", notification.getRequestId(), notification.getChannel(), statusCode, elapsedMillis(startedAt));
            return NotificationSendResult.success(statusCode);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            String errorMessage = "외부 제공자 호출 제한 대기 중 작업이 중단되었습니다.";
            log.warn("Mock 알림 발송 호출 대기 중단. requestId={}, channel={}, elapsedMs={}", notification.getRequestId(), notification.getChannel(), elapsedMillis(startedAt));
            return NotificationSendResult.retryableFailure(null, errorMessage);
        } catch (RestClientResponseException exception) {
            int statusCode = exception.getStatusCode().value();
            String errorMessage = buildHttpErrorMessage(exception);
            log.warn("Mock 알림 발송 HTTP 실패. requestId={}, channel={}, httpStatus={}, elapsedMs={}", notification.getRequestId(), notification.getChannel(), statusCode, elapsedMillis(startedAt), exception);
            if (statusCode == 429 || statusCode == 503) {
                Duration retryAfter = parseRetryAfter(exception.getResponseHeaders());
                return NotificationSendResult.retryableFailure(statusCode, errorMessage, retryAfter);
            }
            if (statusCode == 500 || statusCode == 502) {
                return NotificationSendResult.retryableFailure(statusCode, errorMessage);
            }
            if (statusCode == 504) {
                return NotificationSendResult.deliveryUnknown(statusCode, errorMessage);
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

    private Duration parseRetryAfter(HttpHeaders headers) {
        if (headers == null) {
            return null;
        }
        String value = headers.getFirst(HttpHeaders.RETRY_AFTER);
        if (value == null || value.isBlank()) {
            return null;
        }

        String normalizedValue = value.trim();
        try {
            long seconds = Long.parseLong(normalizedValue);
            return seconds > 0 ? Duration.ofSeconds(seconds) : null;
        } catch (NumberFormatException ignored) {
            try {
                ZonedDateTime retryAt = ZonedDateTime.parse(normalizedValue, DateTimeFormatter.RFC_1123_DATE_TIME);
                Duration retryAfter = Duration.between(clock.instant(), retryAt.toInstant());
                return retryAfter.isPositive() ? retryAfter : null;
            } catch (DateTimeParseException invalidHttpDate) {
                log.warn("Mock 알림 발송 API의 Retry-After 헤더를 해석할 수 없습니다. retryAfter={}", normalizedValue);
                return null;
            }
        }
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
