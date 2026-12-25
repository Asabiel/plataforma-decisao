package com.plataformadecisao.core.analysis;

import java.util.Objects;

/**
 * Achado individual da análise estática sobre uma regra, campo ou decisão DMN (US-019, RN-020).
 */
public record RuleAnalysisFinding(
    AnalysisFindingType findingType,
    AnalysisSeverity severity,
    String targetId,
    String fieldName,
    String message,
    String suggestion
) {
    public RuleAnalysisFinding {
        Objects.requireNonNull(findingType, "findingType é obrigatório.");
        Objects.requireNonNull(severity, "severity é obrigatório.");
        if (message == null || message.isBlank()) {
            throw new IllegalArgumentException("message do achado é obrigatória.");
        }
        message = message.trim();
    }
}
