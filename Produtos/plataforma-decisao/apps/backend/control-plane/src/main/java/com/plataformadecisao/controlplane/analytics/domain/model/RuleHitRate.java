package com.plataformadecisao.controlplane.analytics.domain.model;

public record RuleHitRate(
        String ruleId,
        long hitCount,
        double hitRatePercent,
        boolean dead
) {}
