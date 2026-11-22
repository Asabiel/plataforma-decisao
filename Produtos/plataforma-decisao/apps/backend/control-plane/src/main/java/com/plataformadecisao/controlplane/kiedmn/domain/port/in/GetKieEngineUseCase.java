package com.plataformadecisao.controlplane.kiedmn.domain.port.in;

import com.plataformadecisao.controlplane.kiedmn.domain.model.KieEngine;
import com.plataformadecisao.core.engine.EngineKey;

/**
 * Porta de entrada para consulta detalhada de um motor Apache KIE DMN pelo {@code engineKey}.
 */
public interface GetKieEngineUseCase {

    KieEngine getByKey(EngineKey engineKey);
}
