package com.plataformadecisao.runtime.evaluation.adapter.in.web.dto;

import java.util.List;
import java.util.Map;

/**
 * Resposta REST síncrona da avaliação de decisão em memória (US-005).
 */
public record EvaluateResponse(
    String engineKey,
    int ruleVersion,
    boolean matched,
    boolean fallbackApplied,
    String appliedRuleId,
    Map<String, Object> output,
    double evaluationTimeMs,
    String instanceId,
    String decisionId,
    String variant,
    List<String> enrichmentWarnings
) {
    public EvaluateResponse(
        String engineKey,
        int ruleVersion,
        boolean matched,
        boolean fallbackApplied,
        String appliedRuleId,
        Map<String, Object> output,
        double evaluationTimeMs,
        String instanceId
    ) {
        this(engineKey, ruleVersion, matched, fallbackApplied, appliedRuleId, output, evaluationTimeMs, instanceId, null, "CHAMPION", List.of());
    }

    public EvaluateResponse(
        String engineKey,
        int ruleVersion,
        boolean matched,
        boolean fallbackApplied,
        String appliedRuleId,
        Map<String, Object> output,
        double evaluationTimeMs,
        String instanceId,
        String decisionId,
        String variant
    ) {
        this(engineKey, ruleVersion, matched, fallbackApplied, appliedRuleId, output, evaluationTimeMs, instanceId, decisionId, variant, List.of());
    }
}
