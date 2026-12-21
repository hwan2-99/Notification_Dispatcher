package com.example.infra.persistence.analysis;

import com.example.domain.notification.analysis.FailureAnalysis;
import com.example.domain.notification.analysis.FailureAnalysisCategory;
import com.example.domain.notification.analysis.FailureAnalysisMode;
import com.example.domain.notification.analysis.FailureAnalysisSeverity;
import com.example.domain.notification.entity.NotificationStatus;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Entity
@Table(
        name = "notification_failure_analyses",
        indexes = @Index(
                name = "idx_failure_analyses_request_analyzed",
                columnList = "request_id, analyzed_at"
        )
)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class FailureAnalysisEntity {

    @Id
    @Column(name = "analysis_id", nullable = false, length = 160)
    private String analysisId;

    @Column(name = "request_id", nullable = false, length = 100)
    private String requestId;

    @Enumerated(EnumType.STRING)
    @Column(name = "notification_status", nullable = false, length = 30)
    private NotificationStatus notificationStatus;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private FailureAnalysisCategory category;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private FailureAnalysisSeverity severity;

    @Column(nullable = false, length = 1_000)
    private String summary;

    @Column(name = "recommended_action", nullable = false, length = 4_000)
    private String recommendedAction;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(
            name = "notification_failure_analysis_runbooks",
            joinColumns = @JoinColumn(name = "analysis_id")
    )
    @Column(name = "runbook_reference", nullable = false, length = 300)
    private List<String> runbookReferences = new ArrayList<>();

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private FailureAnalysisMode mode;

    @Column(length = 100)
    private String model;

    @Column(name = "analyzed_at", nullable = false)
    private Instant analyzedAt;

    private FailureAnalysisEntity(FailureAnalysis analysis) {
        this.analysisId = analysis.analysisId();
        this.requestId = analysis.requestId();
        this.notificationStatus = analysis.notificationStatus();
        this.category = analysis.category();
        this.severity = analysis.severity();
        this.summary = analysis.summary();
        this.recommendedAction = analysis.recommendedAction();
        this.runbookReferences = new ArrayList<>(analysis.runbookReferences());
        this.mode = analysis.mode();
        this.model = analysis.model();
        this.analyzedAt = analysis.analyzedAt();
    }

    public static FailureAnalysisEntity from(FailureAnalysis analysis) {
        return new FailureAnalysisEntity(analysis);
    }

    public FailureAnalysis toDomain() {
        return new FailureAnalysis(
                analysisId,
                requestId,
                notificationStatus,
                category,
                severity,
                summary,
                recommendedAction,
                runbookReferences,
                mode,
                model,
                analyzedAt
        );
    }
}
