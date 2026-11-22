package com.plataformadecisao.controlplane.kiedmn.adapter.in.web.dto;

import com.plataformadecisao.controlplane.kiedmn.domain.model.KieSimulationTarget;
import java.util.List;
import java.util.Map;

/**
 * Resposta REST completa da simulação read-only no Sandbox DMN (US-011).
 */
public record SimulateKieDmnResponse(
    String engineKey,
    KieSimulationTarget target,
    Integer ruleVersion,
    String modelNamespace,
    String modelName,
    boolean hasErrors,
    double evaluationTimeMs,
    Map<String, Object> outputs,
    List<KieDmnDecisionResultResponse> decisions,
    List<KieDmnMessageResponse> messages
) {
}
