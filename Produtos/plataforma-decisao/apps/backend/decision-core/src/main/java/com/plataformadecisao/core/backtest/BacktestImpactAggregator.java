package com.plataformadecisao.core.backtest;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

/**
 * Agregador streaming de métricas de impacto e matriz de transição {@code De -> Para} para backtesting (RN-024).
 * Também fornece {@link #sanitizeCsvCell(String)} para proteção contra CSV Injection na exportação.
 */
public class BacktestImpactAggregator {

    private static final int MAX_LATENCY_SAMPLES = 50_000;

    private long totalRows;
    private long unchangedRows;
    private long changedRows;
    private long errorRows;
    private double sumBaselineMs;
    private double sumCandidateMs;
    private int latencyCount;
    private double[] baselineLatencies = new double[128];
    private double[] candidateLatencies = new double[128];

    private final Map<String, Long> baselineDistribution = new TreeMap<>();
    private final Map<String, Long> candidateDistribution = new TreeMap<>();
    private final Map<TransitionKey, Long> transitions = new LinkedHashMap<>();

    public void recordSuccess(String fromValue, String toValue, boolean changed, double baselineMs, double candidateMs) {
        totalRows++;
        String normFrom = normalizeValue(fromValue);
        String normTo = normalizeValue(toValue);
        if (changed) {
            changedRows++;
        } else {
            unchangedRows++;
        }
        baselineDistribution.merge(normFrom, 1L, Long::sum);
        candidateDistribution.merge(normTo, 1L, Long::sum);
        transitions.merge(new TransitionKey(normFrom, normTo), 1L, Long::sum);
        recordLatencies(baselineMs, candidateMs);
    }

    public void recordError() {
        totalRows++;
        errorRows++;
    }

    public BacktestImpactSummary buildSummary() {
        long evaluated = unchangedRows + changedRows;
        double changedPct = evaluated == 0 ? 0.0 : round2((changedRows * 100.0) / evaluated);
        double avgBase = latencyCount == 0 ? 0.0 : round3(sumBaselineMs / latencyCount);
        double avgCand = latencyCount == 0 ? 0.0 : round3(sumCandidateMs / latencyCount);
        double p95Base = computeP95(baselineLatencies, latencyCount);
        double p95Cand = computeP95(candidateLatencies, latencyCount);

        List<TransitionMatrixEntry> matrix = new ArrayList<>(transitions.size());
        for (Map.Entry<TransitionKey, Long> entry : transitions.entrySet()) {
            matrix.add(new TransitionMatrixEntry(entry.getKey().fromValue(), entry.getKey().toValue(), entry.getValue()));
        }
        matrix.sort(Comparator.comparing(TransitionMatrixEntry::fromValue)
            .thenComparing(TransitionMatrixEntry::toValue));

        return new BacktestImpactSummary(
            totalRows,
            unchangedRows,
            changedRows,
            changedPct,
            errorRows,
            baselineDistribution,
            candidateDistribution,
            matrix,
            avgBase,
            p95Base,
            avgCand,
            p95Cand
        );
    }

    public static String normalizeValue(Object value) {
        if (value == null) {
            return "NULL";
        }
        String text = String.valueOf(value).trim();
        return text.isEmpty() ? "EMPTY" : text;
    }

    public static String sanitizeCsvCell(String value) {
        if (value == null) {
            return "";
        }
        String sanitized = value;
        if (!sanitized.isEmpty()) {
            char first = sanitized.charAt(0);
            if (first == '=' || first == '+' || first == '-' || first == '@' || first == '\t' || first == '\r') {
                sanitized = "'" + sanitized;
            }
        }
        if (sanitized.contains(",") || sanitized.contains("\"") || sanitized.contains("\n") || sanitized.contains("\r")) {
            return "\"" + sanitized.replace("\"", "\"\"") + "\"";
        }
        return sanitized;
    }

    private void recordLatencies(double baselineMs, double candidateMs) {
        double safeBase = Math.max(0.0, baselineMs);
        double safeCand = Math.max(0.0, candidateMs);
        sumBaselineMs += safeBase;
        sumCandidateMs += safeCand;
        if (latencyCount < MAX_LATENCY_SAMPLES) {
            if (latencyCount == baselineLatencies.length) {
                int newCap = Math.min(MAX_LATENCY_SAMPLES, baselineLatencies.length * 2);
                baselineLatencies = Arrays.copyOf(baselineLatencies, newCap);
                candidateLatencies = Arrays.copyOf(candidateLatencies, newCap);
            }
            baselineLatencies[latencyCount] = safeBase;
            candidateLatencies[latencyCount] = safeCand;
            latencyCount++;
        }
    }

    private static double computeP95(double[] values, int count) {
        if (count == 0) {
            return 0.0;
        }
        double[] copy = Arrays.copyOf(values, count);
        Arrays.sort(copy);
        int idx = (int) Math.ceil(0.95 * count) - 1;
        idx = Math.max(0, Math.min(count - 1, idx));
        return round3(copy[idx]);
    }

    private static double round2(double value) {
        return Math.round(value * 100.0) / 100.0;
    }

    private static double round3(double value) {
        return Math.round(value * 1000.0) / 1000.0;
    }

    private record TransitionKey(String fromValue, String toValue) {
        TransitionKey {
            fromValue = Objects.requireNonNull(fromValue);
            toValue = Objects.requireNonNull(toValue);
        }
    }
}
