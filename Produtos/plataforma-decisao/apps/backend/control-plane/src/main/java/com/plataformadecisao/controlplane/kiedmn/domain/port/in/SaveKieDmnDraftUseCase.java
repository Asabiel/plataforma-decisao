package com.plataformadecisao.controlplane.kiedmn.domain.port.in;

import com.plataformadecisao.controlplane.kiedmn.domain.exception.InvalidKieEngineMetadataException;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnDraft;
import com.plataformadecisao.core.engine.EngineKey;

/**
 * Porta de entrada para criação ou atualização com controle otimista do rascunho (.dmn) DMN.
 */
public interface SaveKieDmnDraftUseCase {

    KieDmnDraft save(SaveKieDmnDraftCommand command);

    record SaveKieDmnDraftCommand(
        EngineKey engineKey,
        String dmnXml,
        Long expectedVersion,
        String updatedBy
    ) {

        public SaveKieDmnDraftCommand {
            if (engineKey == null) {
                throw new InvalidKieEngineMetadataException("engineKey", "engineKey é obrigatório.");
            }
        }
    }
}
