package com.plataformadecisao.controlplane.ruleset.adapter.in.web.dto;

import com.plataformadecisao.core.rule.HitPolicy;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * Resposta REST de leitura ou gravação de rascunho de Tabela de Decisão.
 */
public record RuleDraftResponse(
    String id,
    String engineKey,
    String ruleType,
    HitPolicy hitPolicy,
    List<DecisionRuleResponse> rules,
    Map<String, Object> defaultOutput,
    Integer basedOnVersion,
    Long version,
    String updatedBy,
    Instant createdAt,
    Instant updatedAt
) {
}
