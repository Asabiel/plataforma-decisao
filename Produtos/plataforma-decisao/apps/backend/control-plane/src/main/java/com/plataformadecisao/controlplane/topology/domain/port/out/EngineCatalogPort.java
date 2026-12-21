package com.plataformadecisao.controlplane.topology.domain.port.out;

import com.plataformadecisao.controlplane.topology.domain.model.TopologyEngineType;
import com.plataformadecisao.core.engine.EngineKey;
import java.util.List;
import java.util.Optional;

/**
 * Porta de saída para leitura do catálogo unificado de motores ({@code NATIVE} e {@code APACHE_KIE_DMN}).
 */
public interface EngineCatalogPort {

    List<EngineSummaryInfo> findAllEngines();

    Optional<EngineSummaryInfo> findByEngineTypeAndKey(TopologyEngineType engineType, EngineKey engineKey);

    record EngineSummaryInfo(
        TopologyEngineType engineType,
        EngineKey engineKey,
        String name,
        Integer latestPublishedVersion
    ) {

        public EngineSummaryInfo(EngineKey engineKey, String name, Integer latestPublishedVersion) {
            this(TopologyEngineType.NATIVE, engineKey, name, latestPublishedVersion);
        }
    }
}
