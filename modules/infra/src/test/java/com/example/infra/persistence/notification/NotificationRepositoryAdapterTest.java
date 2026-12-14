package com.example.infra.persistence.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.domain.notification.entity.Notification;
import com.example.domain.notification.entity.NotificationChannel;
import com.example.domain.notification.entity.NotificationStatus;
import com.example.domain.notification.application.NotificationCursor;
import com.example.global.exception.BusinessException;
import com.example.global.exception.ErrorCode;
import com.example.infra.config.JpaConfig;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.transaction.TestTransaction;

@DataJpaTest
@ContextConfiguration(classes = NotificationRepositoryAdapterTest.TestApplication.class)
@Import({JpaConfig.class, NotificationRepositoryAdapter.class})
class NotificationRepositoryAdapterTest {

    private static final String REQUEST_ID = "order-1001-payment-completed";
    private static final LocalDateTime REQUESTED_AT = LocalDateTime.of(2026, 11, 2, 12, 0);
    private static final LocalDateTime PROCESSING_STARTED_AT = LocalDateTime.of(2026, 11, 2, 12, 1);

    @Autowired
    private com.example.domain.notification.application.port.out.NotificationRepository notificationRepository;

    @Autowired
    private NotificationRepository notificationJpaRepository;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @AfterEach
    void tearDown() {
        if (!TestTransaction.isActive()) {
            notificationJpaRepository.deleteAll();
        }
    }

    @Test
    void 알림을_저장하고_요청_아이디로_조회할_수_있다() {
        Notification notification = createNotification();

        Notification savedNotification = notificationRepository.save(notification);
        Notification foundNotification = notificationRepository.findByRequestId(REQUEST_ID).orElseThrow();
        NotificationEntity persistedEntity = notificationJpaRepository.findByRequestId(REQUEST_ID).orElseThrow();

        assertThat(savedNotification.getId()).isNotNull();
        assertThat(foundNotification.getId()).isEqualTo(savedNotification.getId());
        assertThat(foundNotification.getRequestId()).isEqualTo(REQUEST_ID);
        assertThat(persistedEntity.getCreatedAt()).isNotNull();
        assertThat(persistedEntity.getUpdatedAt()).isNotNull();
    }

    @Test
    void 요청_아이디로_알림_존재_여부를_확인할_수_있다() {
        notificationRepository.save(createNotification());

        boolean exists = notificationRepository.existsByRequestId(REQUEST_ID);
        boolean notExists = notificationRepository.existsByRequestId("not-exists");

        assertThat(exists).isTrue();
        assertThat(notExists).isFalse();
    }

    @Test
    void 알림_발송_상태를_저장할_수_있다() {
        notificationRepository.save(createNotification());
        assertThat(notificationRepository.claimForSending(REQUEST_ID, "attempt-a", PROCESSING_STARTED_AT)).isTrue();
        Notification notification = notificationRepository.findByRequestId(REQUEST_ID).orElseThrow();
        LocalDateTime sentAt = LocalDateTime.of(2026, 11, 2, 12, 1);
        notification.markAsSent(sentAt);

        notificationRepository.save(notification);
        Notification foundNotification = notificationRepository.findByRequestId(REQUEST_ID).orElseThrow();

        assertThat(foundNotification.isSent()).isTrue();
        assertThat(foundNotification.getNotificationDate().getSentAt()).isEqualTo(sentAt);
    }

    @Test
    void 재시도_대기_상태와_실패_정보를_저장할_수_있다() {
        notificationRepository.save(createNotification());
        assertThat(notificationRepository.claimForSending(REQUEST_ID, "attempt-a", PROCESSING_STARTED_AT)).isTrue();
        Notification notification = notificationRepository.findByRequestId(REQUEST_ID).orElseThrow();
        LocalDateTime attemptedAt = LocalDateTime.of(2026, 11, 16, 12, 0);
        LocalDateTime nextRetryAt = attemptedAt.plusSeconds(5);
        notification.markAsRetryWait("Mock API 503", attemptedAt, nextRetryAt);

        notificationRepository.save(notification);
        Notification foundNotification = notificationRepository.findByRequestId(REQUEST_ID).orElseThrow();

        assertThat(foundNotification.getStatus()).isEqualTo(NotificationStatus.RETRY_WAIT);
        assertThat(foundNotification.getNotificationRetry().getRetryCount()).isEqualTo(1);
        assertThat(foundNotification.getNotificationRetry().getLastError()).isEqualTo("Mock API 503");
        assertThat(foundNotification.getNotificationRetry().getLastAttemptAt()).isEqualTo(attemptedAt);
        assertThat(foundNotification.getNotificationRetry().getNextRetryAt()).isEqualTo(nextRetryAt);
    }

    @Test
    void 대기_중인_알림은_한_번만_선점할_수_있다() {
        notificationRepository.save(createNotification());

        boolean firstClaim = notificationRepository.claimForSending(REQUEST_ID, "attempt-a", PROCESSING_STARTED_AT);
        boolean secondClaim = notificationRepository.claimForSending(REQUEST_ID, "attempt-b", PROCESSING_STARTED_AT.plusSeconds(1));
        Notification claimedNotification = notificationRepository.findByRequestId(REQUEST_ID).orElseThrow();

        assertThat(firstClaim).isTrue();
        assertThat(secondClaim).isFalse();
        assertThat(claimedNotification.getStatus()).isEqualTo(NotificationStatus.PROCESSING);
        assertThat(claimedNotification.getNotificationRetry().getProcessingStartedAt()).isEqualTo(PROCESSING_STARTED_AT);
        assertThat(claimedNotification.getNotificationRetry().getProcessingAttemptId()).isEqualTo("attempt-a");
    }

    @Test
    void 재시도_시간이_지난_알림은_다시_선점할_수_있다() {
        notificationRepository.save(createNotification());
        assertThat(notificationRepository.claimForSending(REQUEST_ID, "attempt-a", PROCESSING_STARTED_AT)).isTrue();
        Notification notification = notificationRepository.findByRequestId(REQUEST_ID).orElseThrow();
        LocalDateTime nextRetryAt = PROCESSING_STARTED_AT.plusSeconds(5);
        notification.markAsRetryWait("Mock API 503", PROCESSING_STARTED_AT.plusSeconds(1), nextRetryAt);
        notificationRepository.save(notification);

        boolean beforeDue = notificationRepository.claimForSending(REQUEST_ID, "attempt-before", nextRetryAt.minusNanos(1));
        boolean afterDue = notificationRepository.claimForSending(REQUEST_ID, "attempt-after", nextRetryAt);
        Notification claimedNotification = notificationRepository.findByRequestId(REQUEST_ID).orElseThrow();

        assertThat(beforeDue).isFalse();
        assertThat(afterDue).isTrue();
        assertThat(claimedNotification.getStatus()).isEqualTo(NotificationStatus.PROCESSING);
        assertThat(claimedNotification.getNotificationRetry().getProcessingStartedAt()).isEqualTo(nextRetryAt);
    }

    @Test
    void 처리_제한시간을_초과한_알림을_재시도_대기_상태로_복구할_수_있다() {
        notificationRepository.save(createNotification());
        assertThat(notificationRepository.claimForSending(REQUEST_ID, "attempt-a", PROCESSING_STARTED_AT)).isTrue();
        LocalDateTime recoveredAt = PROCESSING_STARTED_AT.plusSeconds(31);

        int recoveredCount = notificationRepository.recoverStaleProcessing(PROCESSING_STARTED_AT.plusSeconds(30), recoveredAt, "발송 처리 제한시간을 초과했습니다.");
        Notification recoveredNotification = notificationRepository.findByRequestId(REQUEST_ID).orElseThrow();

        assertThat(recoveredCount).isEqualTo(1);
        assertThat(recoveredNotification.getStatus()).isEqualTo(NotificationStatus.RETRY_WAIT);
        assertThat(recoveredNotification.getNotificationRetry().getLastError()).isEqualTo("발송 처리 제한시간을 초과했습니다.");
        assertThat(recoveredNotification.getNotificationRetry().getLastAttemptAt()).isEqualTo(recoveredAt);
        assertThat(recoveredNotification.getNotificationRetry().getNextRetryAt()).isEqualTo(recoveredAt);
        assertThat(recoveredNotification.getNotificationRetry().getProcessingStartedAt()).isNull();
        assertThat(recoveredNotification.getNotificationRetry().getProcessingAttemptId()).isNull();
    }

    @Test
    void 처리_제한시간이_지나지_않은_알림은_복구하지_않는다() {
        notificationRepository.save(createNotification());
        assertThat(notificationRepository.claimForSending(REQUEST_ID, "attempt-a", PROCESSING_STARTED_AT)).isTrue();

        int recoveredCount = notificationRepository.recoverStaleProcessing(PROCESSING_STARTED_AT.minusNanos(1), PROCESSING_STARTED_AT.plusSeconds(1), "발송 처리 제한시간을 초과했습니다.");
        Notification notification = notificationRepository.findByRequestId(REQUEST_ID).orElseThrow();

        assertThat(recoveredCount).isZero();
        assertThat(notification.getStatus()).isEqualTo(NotificationStatus.PROCESSING);
        assertThat(notification.getNotificationRetry().getProcessingStartedAt()).isEqualTo(PROCESSING_STARTED_AT);
    }

    @Test
    void PENDING은_복구_대상에서_제외하고_만기된_일반_RETRY_WAIT만_조회한다() {
        notificationRepository.save(createNotification());
        assertThat(notificationRepository.findDueRetryWaitRequestIds(REQUESTED_AT.plusMinutes(1), 100)).isEmpty();
        assertThat(notificationRepository.claimForSending(REQUEST_ID, "attempt-a", PROCESSING_STARTED_AT)).isTrue();
        Notification notification = notificationRepository.findByRequestId(REQUEST_ID).orElseThrow();
        LocalDateTime nextRetryAt = PROCESSING_STARTED_AT.plusSeconds(5);
        notification.markAsRetryWait("Mock API 503", PROCESSING_STARTED_AT.plusSeconds(1), nextRetryAt);
        notificationRepository.save(notification);

        assertThat(notificationRepository.findDueRetryWaitRequestIds(nextRetryAt.minusNanos(1), 100)).isEmpty();
        assertThat(notificationRepository.findDueRetryWaitRequestIds(nextRetryAt, 100)).containsExactly(REQUEST_ID);
    }

    @Test
    void Retry_After가_만기된_알림만_전용_재발행_대상으로_조회한다() {
        notificationRepository.save(createNotification());
        assertThat(notificationRepository.claimForSending(REQUEST_ID, "attempt-a", PROCESSING_STARTED_AT)).isTrue();
        Notification notification = notificationRepository.findByRequestId(REQUEST_ID).orElseThrow();
        LocalDateTime nextRetryAt = PROCESSING_STARTED_AT.plusSeconds(30);
        notification.markAsRetryWait("Mock API HTTP 429", PROCESSING_STARTED_AT.plusSeconds(1), nextRetryAt, true);
        notificationRepository.save(notification);

        assertThat(notificationRepository.findDueServerDirectedRetryRequestIds(nextRetryAt.minusNanos(1), 100)).isEmpty();
        assertThat(notificationRepository.findDueServerDirectedRetryRequestIds(nextRetryAt, 100)).containsExactly(REQUEST_ID);
        assertThat(notificationRepository.findDueRetryWaitRequestIds(nextRetryAt, 100)).isEmpty();
    }

    @Test
    void Retry_After_만기_알림은_한_인스턴스만_재발행_준비할_수_있다() {
        notificationRepository.save(createNotification());
        assertThat(notificationRepository.claimForSending(REQUEST_ID, "attempt-a", PROCESSING_STARTED_AT)).isTrue();
        Notification notification = notificationRepository.findByRequestId(REQUEST_ID).orElseThrow();
        LocalDateTime nextRetryAt = PROCESSING_STARTED_AT.plusSeconds(30);
        notification.markAsRetryWait("Mock API HTTP 429", PROCESSING_STARTED_AT.plusSeconds(1), nextRetryAt, true);
        notificationRepository.save(notification);

        assertThat(notificationRepository.prepareServerDirectedRetryForDispatch(REQUEST_ID, nextRetryAt.minusNanos(1))).isFalse();
        assertThat(notificationRepository.prepareServerDirectedRetryForDispatch(REQUEST_ID, nextRetryAt)).isTrue();
        assertThat(notificationRepository.prepareServerDirectedRetryForDispatch(REQUEST_ID, nextRetryAt)).isFalse();

        Notification preparedNotification = notificationRepository.findByRequestId(REQUEST_ID).orElseThrow();
        assertThat(preparedNotification.getStatus()).isEqualTo(NotificationStatus.PENDING);
        assertThat(preparedNotification.getNotificationRetry().getRetryCount()).isEqualTo(1);
        assertThat(preparedNotification.getNotificationRetry().getNextRetryAt()).isNull();
        assertThat(preparedNotification.getNotificationRetry().isServerDirectedRetry()).isFalse();
    }

    @Test
    void 일반_재시도_알림은_Retry_After_전용_재발행_대상에서_제외한다() {
        notificationRepository.save(createNotification());
        assertThat(notificationRepository.claimForSending(REQUEST_ID, "attempt-a", PROCESSING_STARTED_AT)).isTrue();
        Notification notification = notificationRepository.findByRequestId(REQUEST_ID).orElseThrow();
        LocalDateTime nextRetryAt = PROCESSING_STARTED_AT.plusSeconds(5);
        notification.markAsRetryWait("Mock API HTTP 503", PROCESSING_STARTED_AT.plusSeconds(1), nextRetryAt);
        notificationRepository.save(notification);

        assertThat(notificationRepository.findDueServerDirectedRetryRequestIds(nextRetryAt, 100)).isEmpty();
    }

    @Test
    void DEAD_알림을_최근_실패_순서로_페이지_조회할_수_있다() {
        saveDeadNotification("request-1", REQUESTED_AT, PROCESSING_STARTED_AT);
        saveDeadNotification("request-2", REQUESTED_AT.plusMinutes(1), PROCESSING_STARTED_AT.plusMinutes(1));

        assertThat(notificationRepository.findByStatus(NotificationStatus.DEAD, 0, 1))
                .extracting(Notification::getRequestId)
                .containsExactly("request-2");
        assertThat(notificationRepository.findByStatus(NotificationStatus.DEAD, 1, 1))
                .extracting(Notification::getRequestId)
                .containsExactly("request-1");
        assertThat(notificationRepository.countByStatus(NotificationStatus.DEAD)).isEqualTo(2);
    }

    @Test
    void 요청자의_최근_7일_알림을_cursor_기준으로_중복_없이_조회한다() {
        LocalDate baseDate = LocalDate.of(2026, 11, 30);
        LocalDateTime from = baseDate.minusDays(6).atStartOfDay();
        LocalDateTime toExclusive = baseDate.plusDays(1).atStartOfDay();
        notificationRepository.save(Notification.create("request-1", "requester-1", "user@example.com", NotificationChannel.EMAIL, "제목", "내용", LocalDateTime.of(2026, 11, 30, 10, 0)));
        notificationRepository.save(Notification.create("request-2", "requester-1", "user@example.com", NotificationChannel.EMAIL, "제목", "내용", LocalDateTime.of(2026, 11, 30, 10, 0)));
        notificationRepository.save(Notification.create("request-3", "requester-1", "user@example.com", NotificationChannel.EMAIL, "제목", "내용", from));
        notificationRepository.save(Notification.create("other-requester", "requester-2", "user@example.com", NotificationChannel.EMAIL, "제목", "내용", LocalDateTime.of(2026, 11, 30, 11, 0)));
        notificationRepository.save(Notification.create("outside-range", "requester-1", "user@example.com", NotificationChannel.EMAIL, "제목", "내용", toExclusive));

        var firstPage = notificationRepository.findRecentByRequester("requester-1", from, toExclusive, List.of(), null, 2);
        Notification last = firstPage.get(firstPage.size() - 1);
        NotificationCursor cursor = new NotificationCursor(baseDate, last.getNotificationDate().getRequestedAt(), last.getId());
        var nextPage = notificationRepository.findRecentByRequester("requester-1", from, toExclusive, List.of(), cursor, 2);

        assertThat(firstPage).extracting(Notification::getRequestId)
                .containsExactly("request-2", "request-1");
        assertThat(nextPage).extracting(Notification::getRequestId)
                .containsExactly("request-3");
    }

    @Test
    void 요청자의_최근_7일_알림을_발송_결과에_해당하는_상태로_필터링한다() {
        LocalDateTime from = LocalDateTime.of(2026, 11, 24, 0, 0);
        LocalDateTime toExclusive = LocalDateTime.of(2026, 12, 1, 0, 0);
        notificationRepository.save(Notification.create(
                "pending-request", "requester-1", "user@example.com", NotificationChannel.EMAIL, "제목", "내용", from.plusHours(1)
        ));
        notificationRepository.save(Notification.restore(
                null,
                "sent-request",
                "requester-1",
                "user@example.com",
                NotificationChannel.EMAIL,
                "제목",
                "내용",
                NotificationStatus.SENT,
                from.plusHours(2),
                from.plusHours(3)
        ));

        var result = notificationRepository.findRecentByRequester(
                "requester-1",
                from,
                toExclusive,
                List.of(NotificationStatus.SENT),
                null,
                20
        );

        assertThat(result).extracting(Notification::getRequestId)
                .containsExactly("sent-request");
    }

    @Test
    void 여러_상태의_알림을_합쳐_cursor_기준으로_중복_없이_조회한다() {
        LocalDate baseDate = LocalDate.of(2026, 11, 30);
        LocalDateTime from = baseDate.minusDays(6).atStartOfDay();
        LocalDateTime toExclusive = baseDate.plusDays(1).atStartOfDay();
        notificationRepository.save(terminalNotification("failed-1", NotificationStatus.FAILED, from.plusHours(5)));
        notificationRepository.save(terminalNotification("dead-1", NotificationStatus.DEAD, from.plusHours(4)));
        notificationRepository.save(terminalNotification("failed-2", NotificationStatus.FAILED, from.plusHours(3)));
        notificationRepository.save(terminalNotification("dead-2", NotificationStatus.DEAD, from.plusHours(2)));
        notificationRepository.save(terminalNotification("sent-excluded", NotificationStatus.SENT, from.plusHours(6)));

        List<NotificationStatus> statuses = List.of(NotificationStatus.FAILED, NotificationStatus.DEAD);
        var firstPage = notificationRepository.findRecentByRequester(
                "requester-1", from, toExclusive, statuses, null, 2
        );
        Notification last = firstPage.get(firstPage.size() - 1);
        NotificationCursor cursor = new NotificationCursor(
                baseDate,
                last.getNotificationDate().getRequestedAt(),
                last.getId()
        );
        var nextPage = notificationRepository.findRecentByRequester(
                "requester-1", from, toExclusive, statuses, cursor, 2
        );

        assertThat(firstPage).extracting(Notification::getRequestId)
                .containsExactly("failed-1", "dead-1");
        assertThat(nextPage).extracting(Notification::getRequestId)
                .containsExactly("failed-2", "dead-2");
    }

    @Test
    void DEAD_알림을_한_번만_재처리_대기_상태로_초기화할_수_있다() {
        saveDeadNotification(REQUEST_ID, REQUESTED_AT, PROCESSING_STARTED_AT);

        boolean firstReset = notificationRepository.resetDeadForRetry(REQUEST_ID);
        boolean secondReset = notificationRepository.resetDeadForRetry(REQUEST_ID);
        Notification resetNotification = notificationRepository.findByRequestId(REQUEST_ID).orElseThrow();

        assertThat(firstReset).isTrue();
        assertThat(secondReset).isFalse();
        assertThat(resetNotification.getStatus()).isEqualTo(NotificationStatus.PENDING);
        assertThat(resetNotification.getNotificationRetry().getRetryCount()).isZero();
        assertThat(resetNotification.getNotificationRetry().getLastError()).isNull();
        assertThat(resetNotification.getNotificationRetry().getLastAttemptAt()).isNull();
        assertThat(resetNotification.getNotificationRetry().getNextRetryAt()).isNull();
        assertThat(resetNotification.getNotificationRetry().getProcessingStartedAt()).isNull();
    }

    @Test
    void DEAD가_아닌_알림은_수동_재처리_상태로_초기화하지_않는다() {
        notificationRepository.save(createNotification());

        assertThat(notificationRepository.resetDeadForRetry(REQUEST_ID)).isFalse();
        assertThat(notificationRepository.findByRequestId(REQUEST_ID).orElseThrow().getStatus())
                .isEqualTo(NotificationStatus.PENDING);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void 발송_처리_트랜잭션이_실패하면_선점_상태가_롤백된다() {
        notificationRepository.save(createNotification());
        TransactionTemplate transactionTemplate = new TransactionTemplate(transactionManager);

        assertThatThrownBy(() -> transactionTemplate.executeWithoutResult(status -> {
            assertThat(notificationRepository.claimForSending(REQUEST_ID, "attempt-a", PROCESSING_STARTED_AT)).isTrue();
            throw new IllegalStateException("발송 실패");
        })).isInstanceOf(IllegalStateException.class);

        Notification notification = notificationRepository.findByRequestId(REQUEST_ID).orElseThrow();
        assertThat(notification.getStatus()).isEqualTo(NotificationStatus.PENDING);
    }

    @Test
    void 동일한_요청_아이디로_알림을_중복_저장할_수_없다() {
        notificationRepository.save(createNotification());

        assertThatThrownBy(() -> notificationRepository.save(createNotification()))
                .isInstanceOfSatisfying(BusinessException.class, exception -> assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.DUPLICATE_NOTIFICATION));
    }

    @Test
    void PROCESSING_알림을_조회하지_않고_발송_완료할_수_있다() {
        notificationRepository.save(createNotification());
        assertThat(notificationRepository.claimForSending(REQUEST_ID, "attempt-a", PROCESSING_STARTED_AT)).isTrue();
        LocalDateTime sentAt = PROCESSING_STARTED_AT.plusSeconds(1);

        assertThat(notificationRepository.markAsSent(REQUEST_ID, "attempt-a", sentAt)).isTrue();
        assertThat(notificationRepository.markAsSent(REQUEST_ID, "attempt-a", sentAt.plusSeconds(1))).isFalse();

        Notification sent = notificationRepository.findByRequestId(REQUEST_ID).orElseThrow();
        assertThat(sent.getStatus()).isEqualTo(NotificationStatus.SENT);
        assertThat(sent.getNotificationDate().getSentAt()).isEqualTo(sentAt);
        assertThat(sent.getNotificationRetry().getProcessingStartedAt()).isNull();
        assertThat(sent.getNotificationRetry().getProcessingAttemptId()).isNull();
    }

    @Test
    void 복구_후_재선점되면_이전_시도의_결과를_거부한다() {
        notificationRepository.save(createNotification());
        assertThat(notificationRepository.claimForSending(REQUEST_ID, "attempt-a", PROCESSING_STARTED_AT)).isTrue();

        LocalDateTime recoveredAt = PROCESSING_STARTED_AT.plusSeconds(31);
        assertThat(notificationRepository.recoverStaleProcessing(PROCESSING_STARTED_AT.plusSeconds(30), recoveredAt, "발송 처리 제한시간을 초과했습니다.")).isEqualTo(1);
        assertThat(notificationRepository.claimForSending(REQUEST_ID, "attempt-b", recoveredAt)).isTrue();

        assertThat(notificationRepository.markAsSent(REQUEST_ID, "attempt-a", recoveredAt.plusSeconds(1))).isFalse();
        assertThat(notificationRepository.findClaimedForUpdate(REQUEST_ID, "attempt-a")).isEmpty();

        Notification currentAttempt = notificationRepository.findClaimedForUpdate(REQUEST_ID, "attempt-b").orElseThrow();
        assertThat(currentAttempt.getStatus()).isEqualTo(NotificationStatus.PROCESSING);
        assertThat(currentAttempt.getNotificationRetry().getProcessingAttemptId()).isEqualTo("attempt-b");
        assertThat(notificationRepository.markAsSent(REQUEST_ID, "attempt-b", recoveredAt.plusSeconds(2))).isTrue();
    }

    private Notification createNotification() {
        return Notification.create(REQUEST_ID, "requester-1", "user@example.com", NotificationChannel.EMAIL, "결제 완료", "주문 결제가 완료되었습니다.", REQUESTED_AT);
    }

    private Notification terminalNotification(
            String requestId,
            NotificationStatus status,
            LocalDateTime requestedAt
    ) {
        return Notification.restore(
                null,
                requestId,
                "requester-1",
                "user@example.com",
                NotificationChannel.EMAIL,
                "제목",
                "내용",
                status,
                requestedAt,
                status == NotificationStatus.SENT ? requestedAt.plusMinutes(1) : null
        );
    }

    private void saveDeadNotification(String requestId, LocalDateTime requestedAt, LocalDateTime attemptedAt) {
        Notification savedNotification = notificationRepository.save(Notification.create(requestId, "requester-1", "user@example.com", NotificationChannel.EMAIL, "결제 완료", "주문 결제가 완료되었습니다.", requestedAt));
        assertThat(notificationRepository.claimForSending(requestId, "attempt-dead", attemptedAt)).isTrue();
        Notification processingNotification = notificationRepository.findByRequestId(requestId).orElseThrow();
        processingNotification.markAsDead("최대 재시도 횟수 초과", attemptedAt.plusSeconds(1));
        notificationRepository.save(processingNotification);
    }

    @SpringBootConfiguration
    @EnableAutoConfiguration
    static class TestApplication {
    }
}
