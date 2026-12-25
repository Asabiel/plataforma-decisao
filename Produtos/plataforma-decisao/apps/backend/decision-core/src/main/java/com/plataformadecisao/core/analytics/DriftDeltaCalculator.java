package com.plataformadecisao.core.analytics;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Calculador puro de delta percentual entre distribuições categóricas de saída.
 */
public final class DriftDeltaCalculator {

    private DriftDeltaCalculator() {}

    public static List<DriftViolation> detect(
            Map<String, Long> baselineDistribution,
            Map<String, Long> currentDistribution,
            DriftPolicy policy
    ) {
        Objects.requireNonNull(policy, "policy é obrigatória");
        if (!policy.enabled()) {
            return List.of();
        }
        Map<String, Long> baseline = baselineDistribution == null ? Map.of() : baselineDistribution;
        Map<String, Long> current = currentDistribution == null ? Map.of() : currentDistribution;

        long baselineTotal = sumValues(baseline);
        long currentTotal = sumValues(current);
        if (baselineTotal < policy.minSamples() || currentTotal < policy.minSamples()) {
            return List.of();
        }

        Set<String> keys = new LinkedHashSet<>();
        keys.addAll(baseline.keySet());
        keys.addAll(current.keySet());

        List<DriftViolation> violations = new ArrayList<>();
        for (String key : keys) {
            long baseCount = Math.max(0L, baseline.getOrDefault(key, 0L));
            long currCount = Math.max(0L, current.getOrDefault(key, 0L));
            double baselinePct = round2((baseCount * 100.0) / baselineTotal);
            double currentPct = round2((currCount * 100.0) / currentTotal);
            double deltaPct = round2(Math.abs(currentPct - baselinePct));
            if (deltaPct > policy.maxDeltaPercent()) {
                violations.add(new DriftViolation(key, baselinePct, currentPct, deltaPct, currentTotal));
            }
        }
        violations.sort(Comparator.comparingDouble(DriftViolation::deltaPercent).reversed()
                .thenComparing(DriftViolation::fieldValue));
        return List.copyOf(violations);
    }

    private static long sumValues(Map<String, Long> map) {
        long total = 0L;
        for (Long value : map.values()) {
            if (value != null && value > 0L) {
                total += value;
            }
        }
        return total;
    }

    private static double round2(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}
