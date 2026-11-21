package com.plataformadecisao.controlplane.ruleset.adapter.in.web.dto;

import com.plataformadecisao.core.rule.HitPolicy;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import java.util.Map;

/**
 * Payload REST para criação ou atualização de rascunho de Tabela de Decisão.
 */
public record SaveRuleDraftRequest(
    String ruleType,

    @NotNull(message = "A política de resolução (hitPolicy) é obrigatória.")
    HitPolicy hitPolicy,

    @NotNull(message = "A lista de regras (rules) é obrigatória.")
    @Valid
    List<DecisionRuleRequest> rules,

    Map<String, Object> defaultOutput,

    Long version
) {
}
