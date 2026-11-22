package com.plataformadecisao.controlplane.kiedmn.adapter.in.web.dto;

import com.plataformadecisao.controlplane.kiedmn.domain.model.KieSimulationTarget;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import java.util.Map;

/**
 * Payload REST de entrada para simulação read-only no Sandbox DMN (US-011).
 */
public record SimulateKieDmnRequest(
    KieSimulationTarget target,
    Integer versionNumber,
    @NotNull(message = "O objeto input é obrigatório.")
    Map<String, Object> input,
    List<String> decisionNames
) {
}
