package com.plataformadecisao.controlplane.sandbox.adapter.out.persistence;

import com.plataformadecisao.controlplane.sandbox.domain.model.PublishedRuleSnapshot;
import com.plataformadecisao.controlplane.sandbox.domain.port.out.PublishedSnapshotReaderPort;
import com.plataformadecisao.core.engine.EngineKey;
import java.util.Optional;
import org.springframework.stereotype.Component;

/**
 * Adaptador padrão até a entrega do repositório de snapshots publicados (US-004).
 */
@Component
public class NoOpPublishedSnapshotReaderAdapter implements PublishedSnapshotReaderPort {

    @Override
    public Optional<PublishedRuleSnapshot> findLatestByEngineKey(EngineKey engineKey) {
        return Optional.empty();
    }

    @Override
    public Optional<PublishedRuleSnapshot> findByEngineKeyAndVersion(EngineKey engineKey, int versionNumber) {
        return Optional.empty();
    }
}
