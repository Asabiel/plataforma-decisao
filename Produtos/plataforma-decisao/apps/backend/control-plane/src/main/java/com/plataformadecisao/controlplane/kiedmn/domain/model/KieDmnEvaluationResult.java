package com.plataformadecisao.controlplane.kiedmn.domain.model;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Resultado completo da avaliação de um modelo DMN contendo saídas consolidadas,
 * decisões do DRD e diagnósticos FEEL (CA-03, CA-05).
 */
public record KieDmnEvaluationResult(
    String modelNamespace,
    String modelName,
    List<KieDmnDecisionResult> decisions,
    Map<String, Object> outputs,
    List<KieDmnMessage> messages,
    boolean hasErrors,
    long durationMicros
) {

    public KieDmnEvaluationResult {
        decisions = decisions == null ? List.of() : List.copyOf(decisions);
        outputs = outputs == null
            ? Map.of()
            : Collections.unmodifiableMap(new LinkedHashMap<>(outputs));
        messages = messages == null ? List.of() : List.copyOf(messages);
    }
}
