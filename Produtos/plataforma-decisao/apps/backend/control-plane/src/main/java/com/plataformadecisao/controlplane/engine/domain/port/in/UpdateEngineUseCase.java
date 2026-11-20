package com.plataformadecisao.controlplane.engine.domain.port.in;

import com.plataformadecisao.controlplane.engine.domain.model.DecisionEngine;
import com.plataformadecisao.core.engine.EngineContract;
import com.plataformadecisao.core.engine.EngineKey;

/**
 * Porta de entrada para atualização de metadados e contrato de um motor existente.
 */
public interface UpdateEngineUseCase {

    DecisionEngine update(UpdateEngineCommand command);

    record UpdateEngineCommand(
        EngineKey engineKey,
        String name,
        String description,
        EngineContract contract,
        Long expectedVersion
    ) {
    }
}
