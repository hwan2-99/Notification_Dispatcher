package com.example.api.notification.dto;

import com.example.domain.notification.analysis.FailureAnalysis;
import com.example.domain.notification.analysis.FailureAnalysisCategory;
import com.example.domain.notification.analysis.FailureAnalysisMode;
import com.example.domain.notification.analysis.FailureAnalysisSeverity;
import com.example.domain.notification.entity.NotificationStatus;
import java.time.Instant;
import java.util.List;

public record FailureAnalysisResponse(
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

    public static FailureAnalysisResponse from(FailureAnalysis analysis) {
        return new FailureAnalysisResponse(
                analysis.analysisId(),
                analysis.requestId(),
                analysis.notificationStatus(),
                analysis.category(),
                analysis.severity(),
                analysis.summary(),
                analysis.recommendedAction(),
                analysis.runbookReferences(),
                analysis.mode(),
                analysis.model(),
                analysis.analyzedAt()
        );
    }
}
