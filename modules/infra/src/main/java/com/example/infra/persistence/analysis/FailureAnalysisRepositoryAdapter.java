package com.example.infra.persistence.analysis;

import com.example.domain.notification.analysis.FailureAnalysis;
import com.example.domain.notification.application.port.out.FailureAnalysisRepository;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class FailureAnalysisRepositoryAdapter implements FailureAnalysisRepository {

    private final FailureAnalysisJpaRepository failureAnalysisJpaRepository;

    @Override
    public FailureAnalysis save(FailureAnalysis analysis) {
        return failureAnalysisJpaRepository.save(FailureAnalysisEntity.from(analysis)).toDomain();
    }

    @Override
    public Optional<FailureAnalysis> findLatestByRequestId(String requestId) {
        return failureAnalysisJpaRepository.findFirstByRequestIdOrderByAnalyzedAtDesc(requestId)
                .map(FailureAnalysisEntity::toDomain);
    }
}
