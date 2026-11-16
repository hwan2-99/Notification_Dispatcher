package com.example.infra.notification;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.example.domain.notification.entity.Notification;
import com.example.domain.notification.entity.NotificationChannel;
import java.time.LocalDateTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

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

        assertThatCode(() -> notificationSender.send(notification)).doesNotThrowAnyException();

        mockServer.verify();
    }

    @Test
    void Mock_API가_서버_오류를_반환하면_발송_예외가_발생한다() {
        Notification notification = createNotification();
        mockServer.expect(requestTo("http://localhost:8081/mock/send")).andRespond(withServerError());

        assertThatThrownBy(() -> notificationSender.send(notification)).isInstanceOf(RestClientResponseException.class);

        mockServer.verify();
    }

    @Test
    void Mock_API_연결에_실패하면_발송_예외가_발생한다() {
        Notification notification = createNotification();
        mockServer.expect(requestTo("http://localhost:8081/mock/send"))
                .andRespond(request -> {
                    throw new ResourceAccessException("read timed out");
                });

        assertThatThrownBy(() -> notificationSender.send(notification)).isInstanceOf(ResourceAccessException.class);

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

        assertThatThrownBy(() -> notificationSender.send(notification))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining(notification.getRequestId());

        mockServer.verify();
    }

    private Notification createNotification() {
        return Notification.create("order-1001-payment-completed", "user@example.com", NotificationChannel.EMAIL, "결제 완료", "주문 결제가 완료되었습니다.", LocalDateTime.of(2026, 11, 16, 12, 0));
    }
}
