package com.plataformadecisao.core.analytics;

/**
 * Violação detectada entre a distribuição de baseline e a janela atual.
 */
public record DriftViolation(
        String fieldValue,
        double baselinePercent,
        double currentPercent,
        double deltaPercent,
        long sampleCount
) {}
