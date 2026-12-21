package com.example.domain.notification.application.port.in;

import com.example.domain.notification.analysis.FailureAnalysis;

public interface GetFailureAnalysisUseCase {

    FailureAnalysis getLatest(String requestId);
}
