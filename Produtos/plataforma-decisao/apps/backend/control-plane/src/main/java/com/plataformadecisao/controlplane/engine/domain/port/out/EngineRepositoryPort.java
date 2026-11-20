package com.plataformadecisao.controlplane.engine.domain.port.out;

import com.plataformadecisao.controlplane.engine.domain.model.DecisionEngine;
import com.plataformadecisao.controlplane.engine.domain.model.EnginePage;
import com.plataformadecisao.controlplane.engine.domain.port.in.ListEnginesUseCase.ListEnginesQuery;
import com.plataformadecisao.core.engine.EngineKey;
import java.util.Optional;

/**
 * Porta de saída para persistência e consulta de motores de decisão.
 */
public interface EngineRepositoryPort {

    boolean existsByEngineKey(EngineKey engineKey);

    DecisionEngine save(DecisionEngine engine);

    Optional<DecisionEngine> findByEngineKey(EngineKey engineKey);

    EnginePage findAll(ListEnginesQuery query);
}
