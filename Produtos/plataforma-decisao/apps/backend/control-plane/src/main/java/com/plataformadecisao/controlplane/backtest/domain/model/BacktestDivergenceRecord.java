package com.plataformadecisao.controlplane.backtest.domain.model;

import java.time.Instant;
import java.util.Map;

public record BacktestDivergenceRecord(
    String id,
    String jobId,
    long rowIndex,
    Map<String, Object> inputMasked,
    Map<String, Object> baselineOutput,
    Map<String, Object> candidateOutput,
    boolean changed,
    String errorMessage,
    String fromValue,
    String toValue,
    Instant expiresAt
) {
    public BacktestDivergenceRecord {
        inputMasked = inputMasked == null ? Map.of() : inputMasked;
        baselineOutput = baselineOutput == null ? Map.of() : baselineOutput;
        candidateOutput = candidateOutput == null ? Map.of() : candidateOutput;
    }
}
