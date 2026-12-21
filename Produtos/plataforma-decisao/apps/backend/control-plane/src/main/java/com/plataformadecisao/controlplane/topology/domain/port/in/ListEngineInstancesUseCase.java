package com.plataformadecisao.controlplane.topology.domain.port.in;

import com.plataformadecisao.controlplane.topology.domain.model.EngineTopologySummary;
import com.plataformadecisao.core.engine.EngineKey;

/**
 * Caso de uso de leitura para listar as instâncias em execução de um motor cadastrado (nativo ou KIE DMN).
 */
public interface ListEngineInstancesUseCase {

    EngineTopologySummary listByEngine(EngineKey engineKey);

    EngineTopologySummary listByKieEngine(EngineKey engineKey);
}
