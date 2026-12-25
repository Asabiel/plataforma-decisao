package com.plataformadecisao.core.audit;

import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Modelo canônico imutável do registro de auditoria de decisão (sem PII em texto puro) (RN-025).
 */
public record DecisionAuditRecord(
    String decisionId,
    String correlationId,
    String engineType,
    String engineKey,
    int ruleVersion,
    String variant,
    String instanceId,
    boolean matched,
    String appliedRuleId,
    boolean hasErrors,
    double evaluationTimeMs,
    Map<String, Object> inputMasked,
    Map<String, Object> outputMasked,
    List<Map<String, Object>> trace,
    Instant evaluatedAt
) {

    public DecisionAuditRecord {
        if (decisionId == null || decisionId.isBlank()) {
            throw new IllegalArgumentException("decisionId é obrigatório.");
        }
        if (engineType == null || engineType.isBlank()) {
            throw new IllegalArgumentException("engineType é obrigatório.");
        }
        if (engineKey == null || engineKey.isBlank()) {
            throw new IllegalArgumentException("engineKey é obrigatório.");
        }
        if (ruleVersion < 1) {
            throw new IllegalArgumentException("ruleVersion deve ser >= 1.");
        }
        variant = (variant == null || variant.isBlank()) ? "CHAMPION" : variant.trim();
        evaluationTimeMs = Math.max(0.0, evaluationTimeMs);
        inputMasked = (inputMasked == null || inputMasked.isEmpty())
            ? Map.of()
            : Collections.unmodifiableMap(new LinkedHashMap<>(inputMasked));
        outputMasked = (outputMasked == null || outputMasked.isEmpty())
            ? Map.of()
            : Collections.unmodifiableMap(new LinkedHashMap<>(outputMasked));
        trace = trace == null ? List.of() : List.copyOf(trace);
        evaluatedAt = Objects.requireNonNull(evaluatedAt, "evaluatedAt é obrigatório.");
    }
}
