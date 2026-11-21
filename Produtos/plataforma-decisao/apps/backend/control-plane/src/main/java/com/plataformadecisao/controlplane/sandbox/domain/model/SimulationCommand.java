package com.plataformadecisao.controlplane.sandbox.domain.model;

import java.util.Map;

/**
 * Comando de entrada para execução de simulação read-only no Sandbox.
 */
public record SimulationCommand(
    String engineKey,
    SimulationTarget target,
    Integer versionNumber,
    Map<String, Object> input
) {
}
