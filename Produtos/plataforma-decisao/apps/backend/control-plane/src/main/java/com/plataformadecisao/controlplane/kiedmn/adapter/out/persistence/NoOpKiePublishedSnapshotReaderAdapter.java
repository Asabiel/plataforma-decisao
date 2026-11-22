package com.plataformadecisao.controlplane.kiedmn.adapter.out.persistence;

import com.plataformadecisao.controlplane.kiedmn.domain.model.PublishedKieDmnSnapshot;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KiePublishedSnapshotReaderPort;
import com.plataformadecisao.core.engine.EngineKey;
import java.util.Optional;
import org.springframework.stereotype.Component;

/**
 * Implementação padrão no-op de leitura de snapshots DMN publicados até a entrega da US-012.
 */
@Component
public class NoOpKiePublishedSnapshotReaderAdapter implements KiePublishedSnapshotReaderPort {

    @Override
    public Optional<PublishedKieDmnSnapshot> findLatestByEngineKey(EngineKey engineKey) {
        return Optional.empty();
    }

    @Override
    public Optional<PublishedKieDmnSnapshot> findByEngineKeyAndVersion(EngineKey engineKey, int versionNumber) {
        return Optional.empty();
    }
}
