package com.plataformadecisao.controlplane.topology.domain.port.out;

import com.plataformadecisao.core.engine.EngineKey;
import java.util.List;
import java.util.Optional;

/**
 * Porta de saída para leitura do catálogo de motores cadastrados e sua última versão publicada.
 */
public interface EngineCatalogPort {

    List<EngineSummaryInfo> findAllEngines();

    Optional<EngineSummaryInfo> findByEngineKey(EngineKey engineKey);

    record EngineSummaryInfo(
        EngineKey engineKey,
        String name,
        Integer latestPublishedVersion
    ) {
    }
}
