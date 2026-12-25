package com.plataformadecisao.controlplane.analytics.domain.model;

import java.time.Instant;
import java.util.Map;

public record AnalyticsRollup(
        String id,
        String engineType,
        String engineKey,
        int ruleVersion,
        Instant bucketStart,
        long totalCount,
        long shadowCount,
        long matchedCount,
        long unmatchedCount,
        long errorCount,
        double latencySumMs,
        Map<String, Long> ruleHitCounts,
        Map<String, Map<String, Long>> outputDistributions,
        Instant expiresAt
) {
    public AnalyticsRollup {
        ruleHitCounts = ruleHitCounts == null ? Map.of() : Map.copyOf(ruleHitCounts);
        outputDistributions = outputDistributions == null ? Map.of() : Map.copyOf(outputDistributions);
    }
}
