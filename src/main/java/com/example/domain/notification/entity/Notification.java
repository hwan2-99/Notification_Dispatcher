package com.example.domain.notification.entity;

import com.example.global.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Entity
@Table(
        name = "notifications",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_notifications_request_id",
                columnNames = "request_id"
        )
)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Notification extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "request_id", nullable = false, updatable = false, length = 100)
    private String requestId;

    @Column(nullable = false, length = 255)
    private String recipient;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private NotificationChannel channel;

    @Column(length = 200)
    private String title;

    @Column(nullable = false, length = 2_000)
    private String content;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private NotificationStatus status;

    @Embedded
    private NotificationDate notificationDate;

    private Notification(String requestId, String recipient, NotificationChannel channel, String title, String content, LocalDateTime requestedAt) {
        this.requestId = requestId;
        this.recipient = recipient;
        this.channel = channel;
        this.title = title;
        this.content = content;
        validate();
        this.status = NotificationStatus.PENDING;
        this.notificationDate = NotificationDate.create(requestedAt);
    }

    public static Notification create(String requestId, String recipient, NotificationChannel channel, String title, String content, LocalDateTime requestedAt) {
        return new Notification(requestId, recipient, channel, title, content, requestedAt);
    }

    public boolean isSent() {
        return status == NotificationStatus.SENT;
    }

    public void markAsSent(LocalDateTime sentAt) {
        if (isSent()) {
            return;
        }

        notificationDate.markAsSent(sentAt);
        status = NotificationStatus.SENT;
    }

    private void validate() {
        validateRequestId();
        validateHasRecipient();
        validateHasChannel();
        validateHasContent();
    }

    private void validateRequestId() {
        if (requestId == null || requestId.isBlank()) {
            throw new IllegalArgumentException("requestId는 필수입니다.");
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
