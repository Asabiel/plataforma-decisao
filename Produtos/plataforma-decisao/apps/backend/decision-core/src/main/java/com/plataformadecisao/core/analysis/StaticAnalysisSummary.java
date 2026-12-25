package com.plataformadecisao.core.analysis;

import java.time.Instant;
import java.util.Objects;

/**
 * Resumo leve da análise estática congelado junto ao snapshot publicado (US-019, RN-020).
 */
public record StaticAnalysisSummary(
    int errorCount,
    int warningCount,
    Instant analyzedAt
) {
    public StaticAnalysisSummary {
        if (errorCount < 0) {
            throw new IllegalArgumentException("errorCount não pode ser negativo.");
        }
        if (warningCount < 0) {
            throw new IllegalArgumentException("warningCount não pode ser negativo.");
        }
        Objects.requireNonNull(analyzedAt, "analyzedAt é obrigatório.");
    }
}
