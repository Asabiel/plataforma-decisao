package com.plataformadecisao.controlplane.audit.domain.model;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * Registro persistido de auditoria de decisão com TTL em {@code decision_audit_logs} (RN-025).
 */
public record DecisionAuditEntry(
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
    Instant evaluatedAt,
    Instant expiresAt
) {
    public DecisionAuditEntry {
        inputMasked = inputMasked == null ? Map.of() : inputMasked;
        outputMasked = outputMasked == null ? Map.of() : outputMasked;
        trace = trace == null ? List.of() : List.copyOf(trace);
    }
}
