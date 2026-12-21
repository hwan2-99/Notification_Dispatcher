package com.example.domain.notification.analysis;

import com.example.domain.notification.entity.NotificationStatus;
import java.time.Instant;
import java.util.List;
import java.util.Objects;

public record FailureAnalysis(
        String analysisId,
        String requestId,
        NotificationStatus notificationStatus,
        FailureAnalysisCategory category,
        FailureAnalysisSeverity severity,
        String summary,
        String recommendedAction,
        List<String> runbookReferences,
        FailureAnalysisMode mode,
        String model,
        Instant analyzedAt
) {

    public FailureAnalysis {
        requireText(analysisId, "analysisId");
        requireText(requestId, "requestId");
        Objects.requireNonNull(notificationStatus, "notificationStatus는 필수입니다.");
        Objects.requireNonNull(category, "category는 필수입니다.");
        Objects.requireNonNull(severity, "severity는 필수입니다.");
        requireText(summary, "summary");
        requireText(recommendedAction, "recommendedAction");
        runbookReferences = runbookReferences == null ? List.of() : List.copyOf(runbookReferences);
        Objects.requireNonNull(mode, "mode는 필수입니다.");
        Objects.requireNonNull(analyzedAt, "analyzedAt은 필수입니다.");
    }

    private static void requireText(String value, String fieldName) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(fieldName + "는 필수입니다.");
        }
    }
}
