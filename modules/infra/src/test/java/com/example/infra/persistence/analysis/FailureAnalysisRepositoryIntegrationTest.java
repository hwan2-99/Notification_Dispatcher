package com.example.infra.persistence.analysis;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.domain.notification.analysis.FailureAnalysis;
import com.example.domain.notification.analysis.FailureAnalysisCategory;
import com.example.domain.notification.analysis.FailureAnalysisMode;
import com.example.domain.notification.analysis.FailureAnalysisSeverity;
import com.example.domain.notification.application.port.out.FailureAnalysisRepository;
import com.example.domain.notification.entity.NotificationStatus;
import com.example.infra.config.JpaConfig;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ContextConfiguration;

@DataJpaTest
@ContextConfiguration(classes = FailureAnalysisRepositoryIntegrationTest.TestApplication.class)
@Import({JpaConfig.class, FailureAnalysisRepositoryAdapter.class})
class FailureAnalysisRepositoryIntegrationTest {

    @Autowired
    private FailureAnalysisRepository failureAnalysisRepository;

    @Autowired
    private FailureAnalysisJpaRepository failureAnalysisJpaRepository;

    @Test
    void 같은_analysisId_결과를_멱등_저장하고_최신_결과를_조회한다() {
        FailureAnalysis original = analysis("초기 분석", Instant.parse("2026-12-21T10:00:00Z"));
        FailureAnalysis updated = analysis("갱신된 분석", Instant.parse("2026-12-21T10:00:01Z"));

        failureAnalysisRepository.save(original);
        failureAnalysisRepository.save(updated);

        assertThat(failureAnalysisJpaRepository.count()).isEqualTo(1);
        assertThat(failureAnalysisRepository.findLatestByRequestId("request-1"))
                .get()
                .extracting(FailureAnalysis::summary)
                .isEqualTo("갱신된 분석");
    }

    private FailureAnalysis analysis(String summary, Instant analyzedAt) {
        return new FailureAnalysis(
                "attempt-1",
                "request-1",
                NotificationStatus.DELIVERY_UNKNOWN,
                FailureAnalysisCategory.DELIVERY_UNCERTAIN,
                FailureAnalysisSeverity.HIGH,
                summary,
                "제공자 처리 결과를 먼저 확인합니다.",
                List.of("delivery-uncertain.md"),
                FailureAnalysisMode.FALLBACK,
                null,
                analyzedAt
        );
    }

    @SpringBootConfiguration
    @EnableAutoConfiguration
    static class TestApplication {
    }
}
