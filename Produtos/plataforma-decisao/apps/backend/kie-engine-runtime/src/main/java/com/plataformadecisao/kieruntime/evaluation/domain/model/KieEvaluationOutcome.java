package com.plataformadecisao.kieruntime.evaluation.domain.model;

import com.plataformadecisao.core.engine.EngineKey;
import com.plataformadecisao.core.ml.AppliedModelInfo;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Resultado completo da avaliação síncrona no {@code kie-engine-runtime}.
 */
public record KieEvaluationOutcome(
    EngineKey engineKey,
    String engineType,
    int ruleVersion,
    String instanceId,
    String modelNamespace,
    String modelName,
    boolean hasErrors,
    double evaluationTimeMs,
    Map<String, Object> outputs,
    List<KieDecisionOutcome> decisions,
    List<KieMessageOutcome> messages,
    String decisionId,
    String variant,
    List<String> enrichmentWarnings,
    List<AppliedModelInfo> appliedModels
) {

    public KieEvaluationOutcome(
        EngineKey engineKey,
        String engineType,
        int ruleVersion,
        String instanceId,
        String modelNamespace,
        String modelName,
        boolean hasErrors,
        double evaluationTimeMs,
        Map<String, Object> outputs,
        List<KieDecisionOutcome> decisions,
        List<KieMessageOutcome> messages
    ) {
        this(engineKey, engineType, ruleVersion, instanceId, modelNamespace, modelName, hasErrors,
            evaluationTimeMs, outputs, decisions, messages, null, "CHAMPION", List.of(), List.of());
    }

    public KieEvaluationOutcome(
        EngineKey engineKey,
        String engineType,
        int ruleVersion,
        String instanceId,
        String modelNamespace,
        String modelName,
        boolean hasErrors,
        double evaluationTimeMs,
        Map<String, Object> outputs,
        List<KieDecisionOutcome> decisions,
        List<KieMessageOutcome> messages,
        String decisionId,
        String variant
    ) {
        this(engineKey, engineType, ruleVersion, instanceId, modelNamespace, modelName, hasErrors,
            evaluationTimeMs, outputs, decisions, messages, decisionId, variant, List.of(), List.of());
    }

    public KieEvaluationOutcome(
        EngineKey engineKey,
        String engineType,
        int ruleVersion,
        String instanceId,
        String modelNamespace,
        String modelName,
        boolean hasErrors,
        double evaluationTimeMs,
        Map<String, Object> outputs,
        List<KieDecisionOutcome> decisions,
        List<KieMessageOutcome> messages,
        String decisionId,
        String variant,
        List<String> enrichmentWarnings
    ) {
        this(engineKey, engineType, ruleVersion, instanceId, modelNamespace, modelName, hasErrors,
            evaluationTimeMs, outputs, decisions, messages, decisionId, variant, enrichmentWarnings, List.of());
    }

    public KieEvaluationOutcome {
        Objects.requireNonNull(engineKey, "engineKey é obrigatório.");
        if (engineType == null || engineType.isBlank()) {
            engineType = KieRuntimeIdentity.ENGINE_TYPE;
        }
        outputs = outputs == null ? Map.of() : Collections.unmodifiableMap(new LinkedHashMap<>(outputs));
        decisions = decisions == null ? List.of() : List.copyOf(decisions);
        messages = messages == null ? List.of() : List.copyOf(messages);
        variant = (variant == null || variant.isBlank()) ? "CHAMPION" : variant;
        enrichmentWarnings = enrichmentWarnings == null ? List.of() : List.copyOf(enrichmentWarnings);
        appliedModels = appliedModels == null ? List.of() : List.copyOf(appliedModels);
    }
}
