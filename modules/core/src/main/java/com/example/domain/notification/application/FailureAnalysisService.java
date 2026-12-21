package com.example.domain.notification.application;

import com.example.domain.notification.analysis.FailureAnalysis;
import com.example.domain.notification.application.port.in.GetFailureAnalysisUseCase;
import com.example.domain.notification.application.port.in.RecordFailureAnalysisUseCase;
import com.example.domain.notification.application.port.out.FailureAnalysisRepository;
import com.example.global.exception.BusinessException;
import com.example.global.exception.ErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class FailureAnalysisService implements GetFailureAnalysisUseCase, RecordFailureAnalysisUseCase {

    private final FailureAnalysisRepository failureAnalysisRepository;

    @Override
    @Transactional
    public FailureAnalysis record(FailureAnalysis analysis) {
        return failureAnalysisRepository.save(analysis);
    }

    @Override
    @Transactional(readOnly = true)
    public FailureAnalysis getLatest(String requestId) {
        return failureAnalysisRepository.findLatestByRequestId(requestId)
                .orElseThrow(() -> new BusinessException(ErrorCode.FAILURE_ANALYSIS_NOT_FOUND));
    }
}
