package com.plataformadecisao.controlplane.kiedmn.domain.port.in;

import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnSimulationCommand;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnSimulationOutcome;

/**
 * Caso de uso de entrada para simulação read-only de modelos DMN no Sandbox do Portal.
 */
public interface SimulateKieDmnUseCase {

    KieDmnSimulationOutcome simulate(KieDmnSimulationCommand command);
}
