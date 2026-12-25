package com.plataformadecisao.controlplane.analytics.domain.model;

import java.util.Map;

public record AnalyticsSummary(
        String engineType,
        String engineKey,
        String window,
        Integer ruleVersion,
        long totalEvaluations,
        long shadowEvaluations,
        long matchedCount,
        long unmatchedCount,
        long errorCount,
        double matchRatePercent,
        double errorRatePercent,
        double avgLatencyMs,
        boolean sampled,
        String primaryOutputField,
        Map<String, Long> outputDistribution
) {
    public AnalyticsSummary {
        outputDistribution = outputDistribution == null ? Map.of() : Map.copyOf(outputDistribution);
    }
}
