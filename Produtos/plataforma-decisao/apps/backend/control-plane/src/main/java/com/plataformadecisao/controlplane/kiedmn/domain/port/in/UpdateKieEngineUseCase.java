package com.plataformadecisao.controlplane.kiedmn.domain.port.in;

import com.plataformadecisao.controlplane.engine.domain.model.EnginePolicies;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.InvalidKieEngineMetadataException;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieEngine;
import com.plataformadecisao.core.engine.EngineKey;

/**
 * Porta de entrada para atualização de metadados e políticas de um motor Apache KIE DMN existente.
 */
public interface UpdateKieEngineUseCase {

    KieEngine update(UpdateKieEngineCommand command);

    record UpdateKieEngineCommand(
        EngineKey engineKey,
        String name,
        String description,
        String modelNamespace,
        String modelName,
        Long expectedVersion,
        EnginePolicies policies
    ) {

        public UpdateKieEngineCommand(
            EngineKey engineKey,
            String name,
            String description,
            String modelNamespace,
            String modelName,
            Long expectedVersion
        ) {
            this(engineKey, name, description, modelNamespace, modelName, expectedVersion, null);
        }

        public UpdateKieEngineCommand {
            if (engineKey == null) {
                throw new InvalidKieEngineMetadataException("engineKey", "engineKey é obrigatório.");
            }
        }
    }
}
