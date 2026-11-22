package com.plataformadecisao.controlplane.kiedmn.domain.port.in;

import com.plataformadecisao.controlplane.kiedmn.domain.exception.InvalidKieEngineMetadataException;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieEngine;
import com.plataformadecisao.core.engine.EngineKey;

/**
 * Porta de entrada para atualização de metadados de um motor Apache KIE DMN existente.
 */
public interface UpdateKieEngineUseCase {

    KieEngine update(UpdateKieEngineCommand command);

    record UpdateKieEngineCommand(
        EngineKey engineKey,
        String name,
        String description,
        String modelNamespace,
        String modelName,
        Long expectedVersion
    ) {

        public UpdateKieEngineCommand {
            if (engineKey == null) {
                throw new InvalidKieEngineMetadataException("engineKey", "engineKey é obrigatório.");
            }
        }
    }
}
