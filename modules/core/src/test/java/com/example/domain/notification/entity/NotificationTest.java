package com.example.domain.notification.entity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDateTime;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class NotificationTest {

    private static final String REQUEST_ID = "order-1001-payment-completed";
    private static final String RECIPIENT = "user@example.com";
    private static final String TITLE = "결제 완료";
    private static final String CONTENT = "주문 결제가 완료되었습니다.";
    private static final LocalDateTime REQUESTED_AT = LocalDateTime.of(2026, 11, 2, 12, 0);

    @Nested
    class Create {

        @Test
        void 알림_생성() {
            Notification notification = createNotification(REQUEST_ID, RECIPIENT, NotificationChannel.EMAIL, CONTENT, REQUESTED_AT);

            assertThat(notification.getId()).isNull();
            assertThat(notification.getRequestId()).isEqualTo(REQUEST_ID);
            assertThat(notification.getRecipient()).isEqualTo(RECIPIENT);
            assertThat(notification.getChannel()).isEqualTo(NotificationChannel.EMAIL);
            assertThat(notification.getTitle()).isEqualTo(TITLE);
            assertThat(notification.getContent()).isEqualTo(CONTENT);
            assertThat(notification.getStatus()).isEqualTo(NotificationStatus.PENDING);
            assertThat(notification.getNotificationDate().getRequestedAt()).isEqualTo(REQUESTED_AT);
            assertThat(notification.getNotificationDate().getSentAt()).isNull();
            assertThat(notification.getNotificationRetry().getRetryCount()).isZero();
            assertThat(notification.getNotificationRetry().getLastError()).isNull();
            assertThat(notification.getNotificationRetry().getLastAttemptAt()).isNull();
            assertThat(notification.getNotificationRetry().getNextRetryAt()).isNull();
            assertThat(notification.getNotificationRetry().getProcessingStartedAt()).isNull();
            assertThat(notification.getNotificationRetry().isServerDirectedRetry()).isFalse();
        }

        @ParameterizedTest
        @NullAndEmptySource
        @ValueSource(strings = {" ", "\t"})
        void 요청_아이디가_없으면_알림을_생성할_수_없다(String requestId) {
            assertThatThrownBy(() -> createNotification(requestId, RECIPIENT, NotificationChannel.EMAIL, CONTENT, REQUESTED_AT))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessage("requestId는 필수입니다.");
        }

        @ParameterizedTest
        @NullAndEmptySource
        @ValueSource(strings = {" ", "\t"})
        void 수신자가_없으면_알림을_생성할_수_없다(String recipient) {
            assertThatThrownBy(() -> createNotification(REQUEST_ID, recipient, NotificationChannel.EMAIL, CONTENT, REQUESTED_AT))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessage("recipient는 필수입니다.");
        }

        @Test
        void 발송_채널이_없으면_알림을_생성할_수_없다() {
            assertThatThrownBy(() -> createNotification(REQUEST_ID, RECIPIENT, null, CONTENT, REQUESTED_AT))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessage("channel은 필수입니다.");
        }

        @ParameterizedTest
        @NullAndEmptySource
        @ValueSource(strings = {" ", "\t"})
        void 내용이_없으면_알림을_생성할_수_없다(String content) {
            assertThatThrownBy(() -> createNotification(REQUEST_ID, RECIPIENT, NotificationChannel.EMAIL, content, REQUESTED_AT))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessage("content는 필수입니다.");
        }

        @Test
        void 요청_일시가_없으면_알림을_생성할_수_없다() {
            assertThatThrownBy(() -> createNotification(REQUEST_ID, RECIPIENT, NotificationChannel.EMAIL, CONTENT, null))
                    .isInstanceOf(NullPointerException.class)
                    .hasMessage("requestedAt은 필수입니다.");
        }
    }

    @Nested
    class Failure {

        @Test
        void 재시도_가능한_실패는_재시도_대기_상태와_실패_정보를_기록한다() {
            Notification notification = createProcessingNotification();
            LocalDateTime attemptedAt = LocalDateTime.of(2026, 11, 16, 12, 0);
            LocalDateTime nextRetryAt = attemptedAt.plusSeconds(5);

            notification.markAsRetryWait("Mock API 503", attemptedAt, nextRetryAt);

            assertThat(notification.getStatus()).isEqualTo(NotificationStatus.RETRY_WAIT);
            assertThat(notification.getNotificationRetry().getRetryCount()).isEqualTo(1);
            assertThat(notification.getNotificationRetry().getLastError()).isEqualTo("Mock API 503");
            assertThat(notification.getNotificationRetry().getLastAttemptAt()).isEqualTo(attemptedAt);
            assertThat(notification.getNotificationRetry().getNextRetryAt()).isEqualTo(nextRetryAt);
            assertThat(notification.getNotificationRetry().getProcessingStartedAt()).isNull();
            assertThat(notification.getNotificationRetry().isServerDirectedRetry()).isFalse();
        }

        @Test
        void 외부_API가_지정한_재시도는_별도_재발행_대상으로_기록한다() {
            Notification notification = createProcessingNotification();
            LocalDateTime attemptedAt = LocalDateTime.of(2026, 11, 16, 12, 0);

            notification.markAsRetryWait("Mock API 429", attemptedAt, attemptedAt.plusSeconds(30), true);

            assertThat(notification.getStatus()).isEqualTo(NotificationStatus.RETRY_WAIT);
            assertThat(notification.getNotificationRetry().isServerDirectedRetry()).isTrue();
        }

        @Test
        void 재시도하지_않는_실패는_실패_상태와_원인을_기록한다() {
            Notification notification = createProcessingNotification();
            LocalDateTime attemptedAt = LocalDateTime.of(2026, 11, 16, 12, 0);

            notification.markAsFailed("Mock API 400", attemptedAt);

            assertThat(notification.getStatus()).isEqualTo(NotificationStatus.FAILED);
            assertThat(notification.getNotificationRetry().getRetryCount()).isZero();
            assertThat(notification.getNotificationRetry().getLastError()).isEqualTo("Mock API 400");
            assertThat(notification.getNotificationRetry().getLastAttemptAt()).isEqualTo(attemptedAt);
            assertThat(notification.getNotificationRetry().getNextRetryAt()).isNull();
            assertThat(notification.getNotificationRetry().getProcessingStartedAt()).isNull();
        }

        @Test
        void 최대_재시도를_초과한_실패는_Dead_상태로_기록한다() {
            Notification notification = createProcessingNotification();
            LocalDateTime attemptedAt = LocalDateTime.of(2026, 11, 16, 12, 0);

            notification.markAsDead("최대 재시도 횟수 초과", attemptedAt);

            assertThat(notification.getStatus()).isEqualTo(NotificationStatus.DEAD);
            assertThat(notification.getNotificationRetry().getLastError()).isEqualTo("최대 재시도 횟수 초과");
            assertThat(notification.getNotificationRetry().getLastAttemptAt()).isEqualTo(attemptedAt);
            assertThat(notification.getNotificationRetry().getNextRetryAt()).isNull();
            assertThat(notification.getNotificationRetry().getProcessingStartedAt()).isNull();
        }

        @Test
        void 발송_결과를_알_수_없는_실패는_발송_불명_상태로_기록한다() {
            Notification notification = createProcessingNotification();
            LocalDateTime attemptedAt = LocalDateTime.of(2026, 11, 16, 12, 0);

            notification.markAsDeliveryUnknown("read timed out", attemptedAt);

            assertThat(notification.getStatus()).isEqualTo(NotificationStatus.DELIVERY_UNKNOWN);
            assertThat(notification.getNotificationRetry().getRetryCount()).isZero();
            assertThat(notification.getNotificationRetry().getLastError()).isEqualTo("read timed out");
            assertThat(notification.getNotificationRetry().getLastAttemptAt()).isEqualTo(attemptedAt);
            assertThat(notification.getNotificationRetry().getNextRetryAt()).isNull();
            assertThat(notification.getNotificationRetry().getProcessingStartedAt()).isNull();
        }

        @Test
        void 처리_중이_아닌_알림에는_실패_결과를_기록할_수_없다() {
            Notification notification = createNotification(REQUEST_ID, RECIPIENT, NotificationChannel.EMAIL, CONTENT, REQUESTED_AT);

            assertThatThrownBy(() -> notification.markAsRetryWait("Mock API 503", LocalDateTime.of(2026, 11, 16, 12, 0), LocalDateTime.of(2026, 11, 16, 12, 0, 5)))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessage("PROCESSING 상태에서만 발송 결과를 기록할 수 있습니다.");
        }
    }

    @Nested
    class Send {

        @Test
        void 알림_발송을_완료하면_발송_상태와_시각이_기록된다() {
            Notification notification = createProcessingNotification();
            LocalDateTime sentAt = LocalDateTime.of(2026, 11, 3, 12, 0);

            notification.markAsSent(sentAt);

            assertThat(notification.isSent()).isTrue();
            assertThat(notification.getStatus()).isEqualTo(NotificationStatus.SENT);
            assertThat(notification.getNotificationDate().getSentAt()).isEqualTo(sentAt);
            assertThat(notification.getNotificationRetry().getProcessingStartedAt()).isNull();
        }

        @Test
        void 이미_발송된_알림은_발송_시각을_변경하지_않는다() {
            Notification notification = createProcessingNotification();
            LocalDateTime firstSentAt = LocalDateTime.of(2026, 11, 3, 12, 0);
            notification.markAsSent(firstSentAt);

            notification.markAsSent(LocalDateTime.of(2026, 11, 3, 12, 1));

            assertThat(notification.getNotificationDate().getSentAt()).isEqualTo(firstSentAt);
        }

        @Test
        void 대기_중인_알림은_바로_발송_완료할_수_없다() {
            Notification notification = createNotification(REQUEST_ID, RECIPIENT, NotificationChannel.EMAIL, CONTENT, REQUESTED_AT);

            assertThatThrownBy(() -> notification.markAsSent(LocalDateTime.of(2026, 11, 3, 12, 0)))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessage("PROCESSING 상태에서만 발송을 완료할 수 있습니다.");
        }
    }

    private Notification createNotification(String requestId, String recipient, NotificationChannel channel, String content, LocalDateTime requestedAt) {
        return Notification.create(requestId, "requester-1", recipient, channel, TITLE, content, requestedAt);
    }

    private Notification createProcessingNotification() {
        return Notification.restore(1L, REQUEST_ID, "requester-1", RECIPIENT, NotificationChannel.EMAIL, TITLE, CONTENT, NotificationStatus.PROCESSING, REQUESTED_AT, null, 0, null, null, null, LocalDateTime.of(2026, 11, 3, 11, 0));
    }
}
