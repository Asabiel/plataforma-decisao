package com.plataformadecisao.controlplane.ruleset.adapter.in.web.dto;

import com.plataformadecisao.core.rule.ConditionOperator;

/**
 * Representação REST de uma condição na resposta de rascunho.
 */
public record RuleConditionResponse(
    String field,
    ConditionOperator operator,
    Object value
) {
}
