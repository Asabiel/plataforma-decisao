package com.plataformadecisao.controlplane.sandbox.adapter.in.web.dto;

import com.plataformadecisao.controlplane.sandbox.domain.model.SimulationTarget;
import java.util.List;
import java.util.Map;

/**
 * Resposta REST detalhada da simulação read-only no Sandbox.
 */
public record SimulationResponse(
    String engineKey,
    SimulationTarget target,
    Integer ruleVersion,
    boolean matched,
    boolean fallbackApplied,
    String appliedRuleId,
    String appliedRuleDescription,
    Map<String, Object> output,
    List<RuleEvaluationTraceResponse> evaluatedRules,
    double evaluationTimeMs
) {
}
