package com.plataformadecisao.controlplane.sandbox.adapter.in.web.dto;

import com.plataformadecisao.core.rule.ConditionOperator;

/**
 * DTO REST com o resultado individual de avaliação de uma condição no Sandbox.
 */
public record ConditionEvaluationTraceResponse(
    String field,
    ConditionOperator operator,
    Object expectedValue,
    Object actualValue,
    boolean satisfied
) {
}
