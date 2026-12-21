package com.example.domain.notification.application.port.in;

import com.example.domain.notification.analysis.FailureAnalysis;

public interface RecordFailureAnalysisUseCase {

    FailureAnalysis record(FailureAnalysis analysis);
}
