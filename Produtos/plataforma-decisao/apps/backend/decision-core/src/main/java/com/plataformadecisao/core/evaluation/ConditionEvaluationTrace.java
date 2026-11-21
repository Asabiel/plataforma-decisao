package com.plataformadecisao.core.evaluation;

import com.plataformadecisao.core.rule.ConditionOperator;

/**
 * Rastro detalhado da avaliação de uma condição individual dentro de uma regra.
 */
public record ConditionEvaluationTrace(
    String field,
    ConditionOperator operator,
    Object expectedValue,
    Object actualValue,
    boolean satisfied
) {
}
