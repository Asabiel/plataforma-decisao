package com.plataformadecisao.controlplane.experiment.domain.port.out;

/**
 * Porta leve usada pelos serviços de publicação/rollback para impedir alteração silenciosa
 * enquanto existir um experimento {@code ACTIVE} no mesmo motor (US-022, CA-05, RN-023).
 */
public interface ActiveExperimentCheckPort {

    ActiveExperimentCheckPort NOOP = (engineType, engineKey) -> false;

    boolean hasActiveExperiment(String engineType, String engineKey);
}
