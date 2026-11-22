package com.plataformadecisao.controlplane.kiedmn.domain.port.in;

import com.plataformadecisao.controlplane.kiedmn.domain.exception.InvalidKieEngineMetadataException;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieEngine;
import com.plataformadecisao.core.engine.EngineKey;

/**
 * Porta de entrada para cadastro de um novo motor de decisão Apache KIE DMN.
 */
public interface CreateKieEngineUseCase {

    KieEngine create(CreateKieEngineCommand command);

    record CreateKieEngineCommand(
        EngineKey engineKey,
        String name,
        String description,
        String modelNamespace,
        String modelName
    ) {

        public CreateKieEngineCommand {
            if (engineKey == null) {
                throw new InvalidKieEngineMetadataException("engineKey", "engineKey é obrigatório.");
            }
        }
    }
}
