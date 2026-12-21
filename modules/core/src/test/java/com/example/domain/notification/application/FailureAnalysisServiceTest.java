package com.example.domain.notification.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import com.example.domain.notification.analysis.FailureAnalysis;
import com.example.domain.notification.analysis.FailureAnalysisCategory;
import com.example.domain.notification.analysis.FailureAnalysisMode;
import com.example.domain.notification.analysis.FailureAnalysisSeverity;
import com.example.domain.notification.application.port.out.FailureAnalysisRepository;
import com.example.domain.notification.entity.NotificationStatus;
import com.example.global.exception.BusinessException;
import com.example.global.exception.ErrorCode;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class FailureAnalysisServiceTest {

    @Mock
    private FailureAnalysisRepository failureAnalysisRepository;

    @InjectMocks
    private FailureAnalysisService failureAnalysisService;

    @Test
    void 최신_실패_분석을_조회할_수_있다() {
        FailureAnalysis analysis = analysis();
        when(failureAnalysisRepository.findLatestByRequestId(analysis.requestId()))
                .thenReturn(Optional.of(analysis));

        assertThat(failureAnalysisService.getLatest(analysis.requestId())).isEqualTo(analysis);
    }

    @Test
    void 분석_결과가_없으면_찾을_수_없음_예외가_발생한다() {
        when(failureAnalysisRepository.findLatestByRequestId("request-1")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> failureAnalysisService.getLatest("request-1"))
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.FAILURE_ANALYSIS_NOT_FOUND));
    }

    private FailureAnalysis analysis() {
        return new FailureAnalysis(
                "attempt-1",
                "request-1",
                NotificationStatus.DELIVERY_UNKNOWN,
                FailureAnalysisCategory.DELIVERY_UNCERTAIN,
                FailureAnalysisSeverity.HIGH,
                "응답 유실 가능성이 있습니다.",
                "제공자 처리 결과를 먼저 확인합니다.",
                List.of("delivery-uncertain.md"),
                FailureAnalysisMode.FALLBACK,
                null,
                Instant.parse("2026-12-21T10:00:00Z")
        );
    }
}
