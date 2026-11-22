package com.plataformadecisao.controlplane.kiedmn.domain.port.out;

import com.plataformadecisao.controlplane.kiedmn.domain.model.KieEngine;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieEnginePage;
import com.plataformadecisao.controlplane.kiedmn.domain.port.in.ListKieEnginesUseCase.ListKieEnginesQuery;
import com.plataformadecisao.core.engine.EngineKey;
import java.util.Optional;

/**
 * Porta de saída para persistência segregada de motores Apache KIE DMN (coleção {@code kie_engines}).
 */
public interface KieEngineRepositoryPort {

    boolean existsByEngineKey(EngineKey engineKey);

    KieEngine save(KieEngine engine);

    Optional<KieEngine> findByEngineKey(EngineKey engineKey);

    KieEnginePage findAll(ListKieEnginesQuery query);
}
