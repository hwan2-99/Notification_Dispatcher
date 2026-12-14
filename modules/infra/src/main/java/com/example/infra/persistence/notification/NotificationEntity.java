package com.example.infra.persistence.notification;

import com.example.domain.notification.entity.Notification;
import com.example.domain.notification.entity.NotificationChannel;
import com.example.domain.notification.entity.NotificationStatus;
import com.example.infra.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Entity
@Table(
        name = "notifications",
        uniqueConstraints = @UniqueConstraint(name = "uk_notifications_request_id", columnNames = "request_id"),
        indexes = {
                @Index(name = "idx_notifications_status_requested_at", columnList = "status, requested_at"),
                @Index(name = "idx_notifications_status_processing_started_at", columnList = "status, processing_started_at"),
                @Index(name = "idx_notifications_status_next_retry_at", columnList = "status, next_retry_at"),
                @Index(name = "idx_notifications_status_last_attempt_at", columnList = "status, last_attempt_at"),
                @Index(name = "idx_notifications_server_retry_due", columnList = "status, server_directed_retry, next_retry_at"),
                @Index(name = "idx_notifications_requester_requested_id", columnList = "requester_id, requested_at, id"),
                @Index(name = "idx_notifications_requester_status_requested_id", columnList = "requester_id, status, requested_at, id")
        }
)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class NotificationEntity extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "request_id", nullable = false, updatable = false, length = 100)
    private String requestId;

    @Column(name = "requester_id", nullable = false, updatable = false, length = 100)
    private String requesterId;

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

    @Embedded
    private NotificationRetry notificationRetry;

    private NotificationEntity(Long id, String requestId, String requesterId, String recipient, NotificationChannel channel, String title, String content, NotificationStatus status, NotificationDate notificationDate, NotificationRetry notificationRetry) {
        this.id = id;
        this.requestId = requestId;
        this.requesterId = requesterId;
        this.recipient = recipient;
        this.channel = channel;
        this.title = title;
        this.content = content;
        this.status = status;
        this.notificationDate = notificationDate;
        this.notificationRetry = notificationRetry;
    }

    public static NotificationEntity from(Notification notification) {
        NotificationDate notificationDate = NotificationDate.of(notification.getNotificationDate().getRequestedAt(), notification.getNotificationDate().getSentAt());
        NotificationRetry notificationRetry = NotificationRetry.from(notification.getNotificationRetry());
        return new NotificationEntity(notification.getId(), notification.getRequestId(), notification.getRequesterId(), notification.getRecipient(), notification.getChannel(), notification.getTitle(), notification.getContent(), notification.getStatus(), notificationDate, notificationRetry);
    }

    public Notification toDomain() {
        NotificationRetry retry = notificationRetry == null ? NotificationRetry.initial() : notificationRetry;
        return Notification.restore(id, requestId, requesterId, recipient, channel, title, content, status, notificationDate.getRequestedAt(), notificationDate.getSentAt(), retry.getRetryCount(), retry.getLastError(), retry.getLastAttemptAt(), retry.getNextRetryAt(), retry.getProcessingStartedAt(), retry.getProcessingAttemptId(), retry.isServerDirectedRetry());
    }
}
