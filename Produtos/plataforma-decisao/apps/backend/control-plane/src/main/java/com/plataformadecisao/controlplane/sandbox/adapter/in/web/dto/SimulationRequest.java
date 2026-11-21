package com.plataformadecisao.controlplane.sandbox.adapter.in.web.dto;

import com.plataformadecisao.controlplane.sandbox.domain.model.SimulationTarget;
import jakarta.validation.constraints.NotNull;
import java.util.Map;

/**
 * Payload REST de entrada para simulação read-only no Sandbox.
 */
public record SimulationRequest(
    SimulationTarget target,
    Integer versionNumber,
    @NotNull(message = "O objeto input é obrigatório.")
    Map<String, Object> input
) {
}
