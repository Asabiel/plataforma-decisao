package com.plataformadecisao.controlplane.sandbox.domain.port.in;

import com.plataformadecisao.controlplane.sandbox.domain.model.SimulationCommand;
import com.plataformadecisao.controlplane.sandbox.domain.model.SimulationOutcome;

/**
 * Caso de uso de simulação read-only de regras no Sandbox do Control Plane.
 */
public interface SimulateRuleUseCase {

    SimulationOutcome simulate(SimulationCommand command);
}
