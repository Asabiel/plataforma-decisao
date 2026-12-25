package com.plataformadecisao.kieruntime.evaluation.adapter.in.web.dto;

import com.plataformadecisao.core.ml.AppliedModelInfo;
import java.util.List;
import java.util.Map;

/**
 * Resposta REST completa da avaliação síncrona DMN pré-compilada.
 */
public record EvaluateKieDmnResponse(
    String engineKey,
    String engineType,
    int ruleVersion,
    String instanceId,
    String modelNamespace,
    String modelName,
    boolean hasErrors,
    double evaluationTimeMs,
    Map<String, Object> outputs,
    List<KieDecisionOutcomeResponse> decisions,
    List<KieMessageOutcomeResponse> messages,
    String decisionId,
    String variant,
    List<String> enrichmentWarnings,
    List<AppliedModelInfo> appliedModels
) {
    public EvaluateKieDmnResponse(
        String engineKey,
        String engineType,
        int ruleVersion,
        String instanceId,
        String modelNamespace,
        String modelName,
        boolean hasErrors,
        double evaluationTimeMs,
        Map<String, Object> outputs,
        List<KieDecisionOutcomeResponse> decisions,
        List<KieMessageOutcomeResponse> messages
    ) {
        this(engineKey, engineType, ruleVersion, instanceId, modelNamespace, modelName, hasErrors,
            evaluationTimeMs, outputs, decisions, messages, null, "CHAMPION", List.of(), List.of());
    }

    public EvaluateKieDmnResponse(
        String engineKey,
        String engineType,
        int ruleVersion,
        String instanceId,
        String modelNamespace,
        String modelName,
        boolean hasErrors,
        double evaluationTimeMs,
        Map<String, Object> outputs,
        List<KieDecisionOutcomeResponse> decisions,
        List<KieMessageOutcomeResponse> messages,
        String decisionId,
        String variant
    ) {
        this(engineKey, engineType, ruleVersion, instanceId, modelNamespace, modelName, hasErrors,
            evaluationTimeMs, outputs, decisions, messages, decisionId, variant, List.of(), List.of());
    }

    public EvaluateKieDmnResponse(
        String engineKey,
        String engineType,
        int ruleVersion,
        String instanceId,
        String modelNamespace,
        String modelName,
        boolean hasErrors,
        double evaluationTimeMs,
        Map<String, Object> outputs,
        List<KieDecisionOutcomeResponse> decisions,
        List<KieMessageOutcomeResponse> messages,
        String decisionId,
        String variant,
        List<String> enrichmentWarnings
    ) {
        this(engineKey, engineType, ruleVersion, instanceId, modelNamespace, modelName, hasErrors,
            evaluationTimeMs, outputs, decisions, messages, decisionId, variant, enrichmentWarnings, List.of());
    }
}
