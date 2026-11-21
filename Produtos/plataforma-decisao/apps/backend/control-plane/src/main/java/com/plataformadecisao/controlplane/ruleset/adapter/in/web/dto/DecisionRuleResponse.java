package com.plataformadecisao.controlplane.ruleset.adapter.in.web.dto;

import java.util.List;
import java.util.Map;

/**
 * Representação REST de uma linha da tabela de decisão na resposta de rascunho.
 */
public record DecisionRuleResponse(
    String id,
    int order,
    int priority,
    String description,
    boolean enabled,
    List<RuleConditionResponse> conditions,
    Map<String, Object> outputs
) {
}
