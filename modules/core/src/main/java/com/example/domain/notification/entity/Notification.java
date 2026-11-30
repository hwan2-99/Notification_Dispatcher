package com.example.domain.notification.entity;

import java.time.LocalDateTime;
import java.util.Objects;
import lombok.Getter;

@Getter
public class Notification {

    private final Long id;
    private final String requestId;
    private final String requesterId;
    private final String recipient;
    private final NotificationChannel channel;
    private final String title;
    private final String content;
    private NotificationStatus status;
    private final NotificationDate notificationDate;
    private final NotificationRetry notificationRetry;

    private Notification(Long id, String requestId, String requesterId, String recipient, NotificationChannel channel, String title, String content, NotificationStatus status, NotificationDate notificationDate, NotificationRetry notificationRetry) {
        this.id = id;
        this.requestId = requestId;
        this.requesterId = requesterId;
        this.recipient = recipient;
        this.channel = channel;
        this.title = title;
        this.content = content;
        this.status = Objects.requireNonNull(status, "status는 필수입니다.");
        this.notificationDate = Objects.requireNonNull(notificationDate, "notificationDate는 필수입니다.");
        this.notificationRetry = Objects.requireNonNull(notificationRetry, "notificationRetry는 필수입니다.");
        validate();
    }

    public static Notification create(String requestId, String requesterId, String recipient, NotificationChannel channel, String title, String content, LocalDateTime requestedAt) {
        return new Notification(null, requestId, requesterId, recipient, channel, title, content, NotificationStatus.PENDING, NotificationDate.create(requestedAt), NotificationRetry.init());
    }

    public static Notification restore(Long id, String requestId, String requesterId, String recipient, NotificationChannel channel, String title, String content, NotificationStatus status, LocalDateTime requestedAt, LocalDateTime sentAt) {
        return restore(id, requestId, requesterId, recipient, channel, title, content, status, requestedAt, sentAt, 0, null, null, null);
    }

    public static Notification restore(Long id, String requestId, String requesterId, String recipient, NotificationChannel channel, String title, String content, NotificationStatus status, LocalDateTime requestedAt, LocalDateTime sentAt, int retryCount, String lastError, LocalDateTime lastAttemptAt, LocalDateTime nextRetryAt) {
        return restore(id, requestId, requesterId, recipient, channel, title, content, status, requestedAt, sentAt, retryCount, lastError, lastAttemptAt, nextRetryAt, null);
    }

    public static Notification restore(Long id, String requestId, String requesterId, String recipient, NotificationChannel channel, String title, String content, NotificationStatus status, LocalDateTime requestedAt, LocalDateTime sentAt, int retryCount, String lastError, LocalDateTime lastAttemptAt, LocalDateTime nextRetryAt, LocalDateTime processingStartedAt) {
        return restore(id, requestId, requesterId, recipient, channel, title, content, status, requestedAt, sentAt, retryCount, lastError, lastAttemptAt, nextRetryAt, processingStartedAt, false);
    }

    public static Notification restore(Long id, String requestId, String requesterId, String recipient, NotificationChannel channel, String title, String content, NotificationStatus status, LocalDateTime requestedAt, LocalDateTime sentAt, int retryCount, String lastError, LocalDateTime lastAttemptAt, LocalDateTime nextRetryAt, LocalDateTime processingStartedAt, boolean serverDirectedRetry) {
        return restore(id, requestId, requesterId, recipient, channel, title, content, status, requestedAt, sentAt, retryCount, lastError, lastAttemptAt, nextRetryAt, processingStartedAt, null, serverDirectedRetry);
    }

    public static Notification restore(Long id, String requestId, String requesterId, String recipient, NotificationChannel channel, String title, String content, NotificationStatus status, LocalDateTime requestedAt, LocalDateTime sentAt, int retryCount, String lastError, LocalDateTime lastAttemptAt, LocalDateTime nextRetryAt, LocalDateTime processingStartedAt, String processingAttemptId, boolean serverDirectedRetry) {
        return new Notification(id, requestId, requesterId, recipient, channel, title, content, status, NotificationDate.restore(requestedAt, sentAt), NotificationRetry.restore(retryCount, lastError, lastAttemptAt, nextRetryAt, processingStartedAt, processingAttemptId, serverDirectedRetry));
    }

    public boolean isSent() {
        return status == NotificationStatus.SENT;
    }

    public boolean hasSameRequest(String requesterId, String recipient, NotificationChannel channel, String title, String content) {
        return Objects.equals(this.requesterId, requesterId)
                && Objects.equals(this.recipient, recipient)
                && this.channel == channel
                && Objects.equals(this.title, title)
                && Objects.equals(this.content, content);
    }

    public void markAsSent(LocalDateTime sentAt) {
        if (isSent()) {
            return;
        }

        if (status != NotificationStatus.PROCESSING) {
            throw new IllegalStateException("PROCESSING 상태에서만 발송을 완료할 수 있습니다.");
        }

        notificationDate.markAsSent(sentAt);
        notificationRetry.completeProcessing();
        status = NotificationStatus.SENT;
    }

    public void markAsRetryWait(String error, LocalDateTime attemptedAt, LocalDateTime nextRetryAt) {
        markAsRetryWait(error, attemptedAt, nextRetryAt, false);
    }

    public void markAsRetryWait(String error, LocalDateTime attemptedAt, LocalDateTime nextRetryAt, boolean serverDirectedRetry) {
        validateProcessingStatus();
        notificationRetry.recordRetry(error, attemptedAt, nextRetryAt, serverDirectedRetry);
        status = NotificationStatus.RETRY_WAIT;
    }

    public void markAsFailed(String error, LocalDateTime attemptedAt) {
        validateProcessingStatus();
        notificationRetry.recordTerminalFailure(error, attemptedAt);
        status = NotificationStatus.FAILED;
    }

    public void markAsDeliveryUnknown(String error, LocalDateTime attemptedAt) {
        validateProcessingStatus();
        notificationRetry.recordTerminalFailure(error, attemptedAt);
        status = NotificationStatus.DELIVERY_UNKNOWN;
    }

    public void markAsDead(String error, LocalDateTime attemptedAt) {
        validateProcessingStatus();
        notificationRetry.recordTerminalFailure(error, attemptedAt);
        status = NotificationStatus.DEAD;
    }

    private void validateProcessingStatus() {
        if (status != NotificationStatus.PROCESSING) {
            throw new IllegalStateException("PROCESSING 상태에서만 발송 결과를 기록할 수 있습니다.");
        }
    }

    private void validate() {
        validateRequestId();
        validateRequesterId();
        validateHasRecipient();
        validateHasChannel();
        validateHasContent();
    }

    private void validateRequestId() {
        if (requestId == null || requestId.isBlank()) {
            throw new IllegalArgumentException("requestId는 필수입니다.");
        }
    }

    private void validateRequesterId() {
        if (requesterId == null || requesterId.isBlank()) {
            throw new IllegalArgumentException("requesterId는 필수입니다.");
        }
    }

    private void validateHasRecipient() {
        if (recipient == null || recipient.isBlank()) {
            throw new IllegalArgumentException("recipient는 필수입니다.");
        }
    }

    private void validateHasChannel() {
        if (channel == null) {
            throw new IllegalArgumentException("channel은 필수입니다.");
        }
    }

    private void validateHasContent() {
        if (content == null || content.isBlank()) {
            throw new IllegalArgumentException("content는 필수입니다.");
        }
    }
}
