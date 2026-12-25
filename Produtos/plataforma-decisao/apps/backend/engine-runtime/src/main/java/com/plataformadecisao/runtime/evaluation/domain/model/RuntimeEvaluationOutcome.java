package com.plataformadecisao.runtime.evaluation.domain.model;

import com.plataformadecisao.core.engine.EngineKey;
import com.plataformadecisao.core.ml.AppliedModelInfo;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Resultado da avaliação síncrona de decisão em memória no {@code engine-runtime}.
 */
public record RuntimeEvaluationOutcome(
    EngineKey engineKey,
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

    public RuntimeEvaluationOutcome(
        EngineKey engineKey,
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

    public RuntimeEvaluationOutcome(
        EngineKey engineKey,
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

    public RuntimeEvaluationOutcome(
        EngineKey engineKey,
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

    public RuntimeEvaluationOutcome {
        Objects.requireNonNull(engineKey, "O engineKey da avaliação é obrigatório.");
        output = (output == null || output.isEmpty())
            ? Map.of()
            : Collections.unmodifiableMap(new LinkedHashMap<>(output));
        if (instanceId == null || instanceId.isBlank()) {
            throw new IllegalArgumentException("O instanceId da avaliação é obrigatório.");
        }
        variant = (variant == null || variant.isBlank()) ? "CHAMPION" : variant;
        enrichmentWarnings = enrichmentWarnings == null ? List.of() : List.copyOf(enrichmentWarnings);
        appliedModels = appliedModels == null ? List.of() : List.copyOf(appliedModels);
    }
}
