package com.example.infra.notification;

import com.example.domain.notification.application.port.out.NotificationSender;
import com.example.domain.notification.entity.Notification;
import com.example.infra.notification.dto.MockSendRequest;
import com.example.infra.notification.dto.MockSendResponse;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

@Slf4j
@Component
@RequiredArgsConstructor
public class HttpNotificationSender implements NotificationSender {

    private final RestClient notificationSenderRestClient;

    @Override
    public void send(Notification notification) {
        long startedAt = System.nanoTime();

        try {
            MockSendResponse response = notificationSenderRestClient.post()
                    .uri("/mock/send")
                    .body(MockSendRequest.from(notification))
                    .retrieve()
                    .body(MockSendResponse.class);
            validateResponse(notification, response);
            log.info("Mock 알림 발송 성공. requestId={}, channel={}, externalStatus={}, elapsedMs={}", notification.getRequestId(), notification.getChannel(), response.result(), elapsedMillis(startedAt));
        } catch (RestClientResponseException exception) {
            log.warn("Mock 알림 발송 HTTP 실패. requestId={}, channel={}, httpStatus={}, elapsedMs={}", notification.getRequestId(), notification.getChannel(), exception.getStatusCode().value(), elapsedMillis(startedAt), exception);
            throw exception;
        } catch (ResourceAccessException exception) {
            log.warn("Mock 알림 발송 연결 실패. requestId={}, channel={}, elapsedMs={}", notification.getRequestId(), notification.getChannel(), elapsedMillis(startedAt), exception);
            throw exception;
        } catch (RuntimeException exception) {
            log.warn("Mock 알림 발송 응답 처리 실패. requestId={}, channel={}, elapsedMs={}", notification.getRequestId(), notification.getChannel(), elapsedMillis(startedAt), exception);
            throw exception;
        }
    }

    private void validateResponse(Notification notification, MockSendResponse response) {
        if (response == null || !"SUCCESS".equals(response.result()) || !Objects.equals(notification.getRequestId(), response.requestId())) {
            throw new IllegalStateException("Mock 발송 API 응답이 올바르지 않습니다. requestId=" + notification.getRequestId());
        }
    }

    private long elapsedMillis(long startedAt) {
        return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAt);
    }
}
