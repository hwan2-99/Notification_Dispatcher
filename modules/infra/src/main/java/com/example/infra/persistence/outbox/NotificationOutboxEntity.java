package com.example.infra.persistence.outbox;

import com.example.domain.notification.outbox.NotificationOutbox;
import com.example.infra.persistence.BaseEntity;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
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
        name = "notification_outbox",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_notification_outbox_event_id", columnNames = "event_id"),
                @UniqueConstraint(name = "uk_notification_outbox_request_id", columnNames = "request_id")
        },
        indexes = {
                @Index(name = "idx_notification_outbox_dispatch", columnList = "status, next_attempt_at"),
                @Index(name = "idx_notification_outbox_processing", columnList = "status, processing_started_at")
        }
)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class NotificationOutboxEntity extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Embedded
    private NotificationOutboxEntityEvent event;

    @Embedded
    private NotificationOutboxEntityDispatch dispatch;

    private NotificationOutboxEntity(Long id, NotificationOutboxEntityEvent event, NotificationOutboxEntityDispatch dispatch) {
        this.id = id;
        this.event = event;
        this.dispatch = dispatch;
    }

    public static NotificationOutboxEntity from(NotificationOutbox outbox) {
        return new NotificationOutboxEntity(
                outbox.id(),
                NotificationOutboxEntityEvent.from(outbox.event()),
                NotificationOutboxEntityDispatch.from(outbox.dispatch())
        );
    }

    public NotificationOutbox toDomain() {
        return new NotificationOutbox(id, event.toDomain(), dispatch.toDomain());
    }
}
