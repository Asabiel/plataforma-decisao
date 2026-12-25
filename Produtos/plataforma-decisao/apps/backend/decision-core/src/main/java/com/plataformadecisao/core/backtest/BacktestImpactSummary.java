package com.plataformadecisao.core.backtest;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Resumo agregado de impacto produzido por um job de backtesting (RN-024).
 */
public record BacktestImpactSummary(
    long totalRows,
    long unchangedRows,
    long changedRows,
    double changedPercentage,
    long errorRows,
    Map<String, Long> baselineDistribution,
    Map<String, Long> candidateDistribution,
    List<TransitionMatrixEntry> transitionMatrix,
    double avgBaselineMs,
    double p95BaselineMs,
    double avgCandidateMs,
    double p95CandidateMs
) {

    public BacktestImpactSummary {
        baselineDistribution = baselineDistribution == null
            ? Map.of()
            : Collections.unmodifiableMap(new LinkedHashMap<>(baselineDistribution));
        candidateDistribution = candidateDistribution == null
            ? Map.of()
            : Collections.unmodifiableMap(new LinkedHashMap<>(candidateDistribution));
        transitionMatrix = transitionMatrix == null ? List.of() : List.copyOf(transitionMatrix);
    }
}
