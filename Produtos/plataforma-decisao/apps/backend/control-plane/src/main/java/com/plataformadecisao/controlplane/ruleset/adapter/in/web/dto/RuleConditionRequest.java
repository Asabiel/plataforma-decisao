package com.plataformadecisao.controlplane.ruleset.adapter.in.web.dto;

import com.plataformadecisao.core.rule.ConditionOperator;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/**
 * Payload de condição individual na requisição de gravação de rascunho.
 */
public record RuleConditionRequest(
    @NotBlank(message = "O nome do campo da condição é obrigatório.")
    String field,

    @NotNull(message = "O operador da condição é obrigatório.")
    ConditionOperator operator,

    @NotNull(message = "O valor da condição é obrigatório.")
    Object value
) {
}
