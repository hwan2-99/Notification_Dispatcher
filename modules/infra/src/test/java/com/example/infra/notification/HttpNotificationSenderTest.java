package com.example.infra.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.example.domain.notification.application.port.out.NotificationSendResult;
import com.example.domain.notification.entity.Notification;
import com.example.domain.notification.entity.NotificationChannel;
import java.net.ConnectException;
import java.time.LocalDateTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

class HttpNotificationSenderTest {

    private MockRestServiceServer mockServer;
    private HttpNotificationSender notificationSender;

    @BeforeEach
    void setUp() {
        RestClient.Builder restClientBuilder = RestClient.builder().baseUrl("http://localhost:8081");
        mockServer = MockRestServiceServer.bindTo(restClientBuilder).build();
        notificationSender = new HttpNotificationSender(restClientBuilder.build());
    }

    @Test
    void Mock_API가_성공하면_알림_발송을_완료한다() {
        Notification notification = createNotification();
        mockServer.expect(requestTo("http://localhost:8081/mock/send"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(content().json("""
                        {
                          "requestId": "order-1001-payment-completed",
                          "channelType": "EMAIL",
                          "receiver": "user@example.com",
                          "message": "주문 결제가 완료되었습니다.",
                          "metadata": {}
                        }
                        """))
                .andRespond(withSuccess("""
                        {
                          "result": "SUCCESS",
                          "requestId": "order-1001-payment-completed",
                          "channelType": "EMAIL",
                          "processedAt": "2026-11-16T12:00:00Z",
                          "latencyMs": 15
                        }
                        """, MediaType.APPLICATION_JSON));

        NotificationSendResult result = notificationSender.send(notification);

        assertThat(result.isSuccess()).isTrue();
        assertThat(result.externalStatusCode()).isEqualTo(200);
        mockServer.verify();
    }

    @Test
    void Mock_API가_서버_오류를_반환하면_재시도_가능한_실패로_분류한다() {
        Notification notification = createNotification();
        mockServer.expect(requestTo("http://localhost:8081/mock/send")).andRespond(withServerError());

        NotificationSendResult result = notificationSender.send(notification);

        assertThat(result.isRetryable()).isTrue();
        assertThat(result.externalStatusCode()).isEqualTo(500);
        mockServer.verify();
    }

    @Test
    void Mock_API_응답을_기다리다_시간을_초과하면_발송_결과_불명으로_분류한다() {
        Notification notification = createNotification();
        mockServer.expect(requestTo("http://localhost:8081/mock/send"))
                .andRespond(request -> {
                    throw new ResourceAccessException("read timed out");
                });

        NotificationSendResult result = notificationSender.send(notification);

        assertThat(result.isDeliveryUnknown()).isTrue();
        assertThat(result.externalStatusCode()).isNull();
        assertThat(result.errorMessage()).contains("read timed out");
        mockServer.verify();
    }

    @Test
    void Mock_API에_연결하지_못하면_재시도_가능한_실패로_분류한다() {
        Notification notification = createNotification();
        mockServer.expect(requestTo("http://localhost:8081/mock/send"))
                .andRespond(request -> {
                    throw new ResourceAccessException("connection refused", new ConnectException("connection refused"));
                });

        NotificationSendResult result = notificationSender.send(notification);

        assertThat(result.isRetryable()).isTrue();
        assertThat(result.externalStatusCode()).isNull();
        assertThat(result.errorMessage()).contains("connection refused");
        mockServer.verify();
    }

    @Test
    void Mock_API가_잘못된_요청을_반환하면_재시도할_수_없는_실패로_분류한다() {
        Notification notification = createNotification();
        mockServer.expect(requestTo("http://localhost:8081/mock/send")).andRespond(withStatus(HttpStatus.BAD_REQUEST));

        NotificationSendResult result = notificationSender.send(notification);

        assertThat(result.isSuccess()).isFalse();
        assertThat(result.isRetryable()).isFalse();
        assertThat(result.externalStatusCode()).isEqualTo(400);
        mockServer.verify();
    }

    @Test
    void Mock_API가_호출_제한을_반환하면_재시도_가능한_실패로_분류한다() {
        Notification notification = createNotification();
        mockServer.expect(requestTo("http://localhost:8081/mock/send")).andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));

        NotificationSendResult result = notificationSender.send(notification);

        assertThat(result.isRetryable()).isTrue();
        assertThat(result.externalStatusCode()).isEqualTo(429);
        mockServer.verify();
    }

    @Test
    void Mock_API가_다른_요청_아이디를_반환하면_잘못된_응답으로_처리한다() {
        Notification notification = createNotification();
        mockServer.expect(requestTo("http://localhost:8081/mock/send"))
                .andRespond(withSuccess("""
                        {
                          "result": "SUCCESS",
                          "requestId": "other-request",
                          "channelType": "EMAIL",
                          "processedAt": "2026-11-16T12:00:00Z",
                          "latencyMs": 15
                        }
                        """, MediaType.APPLICATION_JSON));

        NotificationSendResult result = notificationSender.send(notification);

        assertThat(result.isSuccess()).isFalse();
        assertThat(result.isRetryable()).isFalse();
        assertThat(result.errorMessage()).contains(notification.getRequestId());
        mockServer.verify();
    }

    private Notification createNotification() {
        return Notification.create("order-1001-payment-completed", "user@example.com", NotificationChannel.EMAIL, "결제 완료", "주문 결제가 완료되었습니다.", LocalDateTime.of(2026, 11, 16, 12, 0));
    }
}
