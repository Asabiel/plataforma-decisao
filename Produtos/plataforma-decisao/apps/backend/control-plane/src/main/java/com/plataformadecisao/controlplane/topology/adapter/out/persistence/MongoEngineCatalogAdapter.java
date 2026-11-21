package com.plataformadecisao.controlplane.topology.adapter.out.persistence;

import com.plataformadecisao.controlplane.engine.adapter.out.persistence.SpringDataEngineRepository;
import com.plataformadecisao.controlplane.topology.domain.port.out.EngineCatalogPort;
import com.plataformadecisao.core.engine.EngineKey;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Component;

/**
 * Adaptador de leitura do catálogo de motores cadastrados em {@code engines} para o contexto de topologia.
 */
@Component
public class MongoEngineCatalogAdapter implements EngineCatalogPort {

    private final SpringDataEngineRepository engineRepository;

    public MongoEngineCatalogAdapter(SpringDataEngineRepository engineRepository) {
        this.engineRepository = engineRepository;
    }

    @Override
    public List<EngineSummaryInfo> findAllEngines() {
        return engineRepository.findAll().stream()
            .map(doc -> new EngineSummaryInfo(
                new EngineKey(doc.getEngineKey()),
                doc.getName(),
                doc.getLatestPublishedVersion()
            ))
            .toList();
    }

    @Override
    public Optional<EngineSummaryInfo> findByEngineKey(EngineKey engineKey) {
        return engineRepository.findByEngineKey(engineKey.value())
            .map(doc -> new EngineSummaryInfo(
                new EngineKey(doc.getEngineKey()),
                doc.getName(),
                doc.getLatestPublishedVersion()
            ));
    }
}
