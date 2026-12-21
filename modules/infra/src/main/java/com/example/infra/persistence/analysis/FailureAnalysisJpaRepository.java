package com.example.infra.persistence.analysis;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FailureAnalysisJpaRepository extends JpaRepository<FailureAnalysisEntity, String> {

    Optional<FailureAnalysisEntity> findFirstByRequestIdOrderByAnalyzedAtDesc(String requestId);
}
