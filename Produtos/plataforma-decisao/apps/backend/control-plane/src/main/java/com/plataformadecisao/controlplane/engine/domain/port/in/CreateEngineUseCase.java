package com.plataformadecisao.controlplane.engine.domain.port.in;

import com.plataformadecisao.controlplane.engine.domain.model.DecisionEngine;
import com.plataformadecisao.core.engine.EngineContract;
import com.plataformadecisao.core.engine.EngineKey;

/**
 * Porta de entrada para cadastro de um novo motor de decisão.
 */
public interface CreateEngineUseCase {

    DecisionEngine create(CreateEngineCommand command);

    record CreateEngineCommand(
        EngineKey engineKey,
        String name,
        String description,
        EngineContract contract
    ) {
    }
}
