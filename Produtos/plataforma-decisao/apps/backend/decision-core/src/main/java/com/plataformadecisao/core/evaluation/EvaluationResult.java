package com.plataformadecisao.core.evaluation;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Resultado completo e determinístico da avaliação de uma definição de regras.
 */
public record EvaluationResult(
    boolean matched,
    boolean fallbackApplied,
    String appliedRuleId,
    String appliedRuleDescription,
    Map<String, Object> output,
    List<RuleEvaluationTrace> evaluatedRules,
    long durationMicros
) {

    public EvaluationResult {
        output = (output == null || output.isEmpty())
            ? Map.of()
            : Collections.unmodifiableMap(new LinkedHashMap<>(output));
        evaluatedRules = evaluatedRules == null ? List.of() : List.copyOf(evaluatedRules);
        durationMicros = Math.max(0L, durationMicros);
    }
}
