package com.plataformadecisao.controlplane.ruleset.adapter.in.web.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Map;

/**
 * Payload de regra (linha) individual na requisição de gravação de rascunho.
 */
public record DecisionRuleRequest(
    @NotBlank(message = "O identificador da regra (id) é obrigatório.")
    String id,

    int priority,

    @Size(max = 255, message = "A descrição da regra deve ter no máximo 255 caracteres.")
    String description,

    Boolean enabled,

    @Valid
    List<RuleConditionRequest> conditions,

    @NotNull(message = "O mapa de saídas da regra é obrigatório.")
    Map<String, Object> outputs
) {
}
