package com.plataformadecisao.core.explainability;

import java.util.List;

/**
 * Resultado da busca contrafactual determinística (US-029, RN-030).
 */
public record CounterfactualResult(
    boolean achieved,
    int iterationsExecuted,
    Object originalOutputValue,
    Object achievedOutputValue,
    List<CounterfactualChange> changes,
    String summary
) {

    public CounterfactualResult {
        changes = changes == null ? List.of() : List.copyOf(changes);
        summary = summary == null ? "" : summary;
    }
}
