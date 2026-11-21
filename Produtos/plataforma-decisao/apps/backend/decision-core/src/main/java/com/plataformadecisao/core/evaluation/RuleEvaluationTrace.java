package com.plataformadecisao.core.evaluation;

import java.util.List;

/**
 * Rastro da avaliação de uma linha (regra) da Tabela de Decisão.
 */
public record RuleEvaluationTrace(
    String ruleId,
    int order,
    int priority,
    String description,
    RuleEvaluationStatus status,
    boolean fallback,
    List<ConditionEvaluationTrace> conditionResults
) {

    public RuleEvaluationTrace {
        conditionResults = conditionResults == null ? List.of() : List.copyOf(conditionResults);
    }
}
