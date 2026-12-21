package com.example.domain.notification.application.port.out;

import com.example.domain.notification.analysis.FailureAnalysis;
import java.util.Optional;

public interface FailureAnalysisRepository {

    FailureAnalysis save(FailureAnalysis analysis);

    Optional<FailureAnalysis> findLatestByRequestId(String requestId);
}
