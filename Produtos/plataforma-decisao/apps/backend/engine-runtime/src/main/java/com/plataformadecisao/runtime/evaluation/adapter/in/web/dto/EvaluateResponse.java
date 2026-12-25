package com.plataformadecisao.runtime.evaluation.adapter.in.web.dto;

import com.plataformadecisao.core.ml.AppliedModelInfo;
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
    List<String> enrichmentWarnings,
    List<AppliedModelInfo> appliedModels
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
        this(engineKey, ruleVersion, matched, fallbackApplied, appliedRuleId, output, evaluationTimeMs, instanceId, null, "CHAMPION", List.of(), List.of());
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
        this(engineKey, ruleVersion, matched, fallbackApplied, appliedRuleId, output, evaluationTimeMs, instanceId, decisionId, variant, List.of(), List.of());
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
        String variant,
        List<String> enrichmentWarnings
    ) {
        this(engineKey, ruleVersion, matched, fallbackApplied, appliedRuleId, output, evaluationTimeMs, instanceId, decisionId, variant, enrichmentWarnings, List.of());
    }
}
