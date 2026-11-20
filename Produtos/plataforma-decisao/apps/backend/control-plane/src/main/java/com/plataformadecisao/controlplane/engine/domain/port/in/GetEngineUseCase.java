package com.plataformadecisao.controlplane.engine.domain.port.in;

import com.plataformadecisao.controlplane.engine.domain.model.DecisionEngine;
import com.plataformadecisao.core.engine.EngineKey;

/**
 * Porta de entrada para consulta detalhada de um motor de decisão.
 */
public interface GetEngineUseCase {

    DecisionEngine getByKey(EngineKey engineKey);
}
