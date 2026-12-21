package com.example.domain.notification.event;

import com.example.domain.notification.analysis.FailureAnalysis;
import com.example.domain.notification.analysis.FailureAnalysisCategory;
import com.example.domain.notification.analysis.FailureAnalysisMode;
import com.example.domain.notification.analysis.FailureAnalysisSeverity;
import com.example.domain.notification.entity.NotificationStatus;
import java.time.Instant;
import java.util.List;

public record FailureAnalysisCompletedEvent(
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

    public FailureAnalysis toAnalysis() {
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
