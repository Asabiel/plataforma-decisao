package com.plataformadecisao.controlplane.engine.domain.port.out;

import com.plataformadecisao.core.engine.EngineContract;
import com.plataformadecisao.core.engine.EngineKey;

/**
 * Porta de saída para verificar se uma atualização de contrato é compatível com rascunhos ativos (RN-011).
 */
@FunctionalInterface
public interface EngineContractCompatibilityPort {

    void ensureCompatibleWithActiveDraft(
        EngineKey engineKey,
        EngineContract currentContract,
        EngineContract proposedContract
    );
}
