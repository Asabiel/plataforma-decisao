package com.plataformadecisao.kieruntime.evaluation.domain.model;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Resultado bruto retornado pelo avaliador DMN pré-compilado antes da composição com metadados do runtime.
 */
public record KieEvaluationResult(
    String modelNamespace,
    String modelName,
    boolean hasErrors,
    long durationMicros,
    Map<String, Object> outputs,
    List<KieDecisionOutcome> decisions,
    List<KieMessageOutcome> messages
) {

    public KieEvaluationResult {
        outputs = outputs == null ? Map.of() : Collections.unmodifiableMap(new LinkedHashMap<>(outputs));
        decisions = decisions == null ? List.of() : List.copyOf(decisions);
        messages = messages == null ? List.of() : List.copyOf(messages);
    }
}
