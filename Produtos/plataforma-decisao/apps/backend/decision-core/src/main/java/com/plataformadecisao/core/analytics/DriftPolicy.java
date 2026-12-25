package com.plataformadecisao.core.analytics;

/**
 * Política de detecção de decision drift e regras mortas por motor (US-026, RN-027).
 */
public record DriftPolicy(
        boolean enabled,
        String primaryOutputField,
        int baselineWindowHours,
        int currentWindowHours,
        double maxDeltaPercent,
        int minSamples,
        int deadRuleWindowDays
) {
    public DriftPolicy {
        if (baselineWindowHours < 1 || baselineWindowHours > 2160) {
            throw new IllegalArgumentException("baselineWindowHours deve estar entre 1 e 2160");
        }
        if (currentWindowHours < 1 || currentWindowHours > 720) {
            throw new IllegalArgumentException("currentWindowHours deve estar entre 1 e 720");
        }
        if (Double.isNaN(maxDeltaPercent) || maxDeltaPercent <= 0.0 || maxDeltaPercent > 100.0) {
            throw new IllegalArgumentException("maxDeltaPercent deve estar entre (0, 100]");
        }
        if (minSamples < 1 || minSamples > 1_000_000) {
            throw new IllegalArgumentException("minSamples deve estar entre 1 e 1000000");
        }
        if (deadRuleWindowDays < 1 || deadRuleWindowDays > 365) {
            throw new IllegalArgumentException("deadRuleWindowDays deve estar entre 1 e 365");
        }
        primaryOutputField = primaryOutputField == null ? null : primaryOutputField.trim();
        if (primaryOutputField != null && primaryOutputField.isEmpty()) {
            primaryOutputField = null;
        }
    }

    public static DriftPolicy defaultPolicy() {
        return new DriftPolicy(false, null, 24, 1, 15.0, 100, 30);
    }
}
