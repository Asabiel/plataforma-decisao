package com.plataformadecisao.controlplane.kiedmn.adapter.out.persistence;

import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnSnapshot;
import com.plataformadecisao.controlplane.kiedmn.domain.model.PublishedKieDmnSnapshot;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieDmnSnapshotRepositoryPort;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KiePublishedSnapshotReaderPort;
import com.plataformadecisao.core.engine.EngineKey;
import java.util.Optional;
import org.springframework.stereotype.Component;

/**
 * Implementação real de leitura de snapshots DMN publicados para simulação Sandbox {@code target=PUBLISHED} (US-012).
 */
@Component
public class MongoKiePublishedSnapshotReaderAdapter implements KiePublishedSnapshotReaderPort {

    private final KieDmnSnapshotRepositoryPort snapshotRepository;

    public MongoKiePublishedSnapshotReaderAdapter(KieDmnSnapshotRepositoryPort snapshotRepository) {
        this.snapshotRepository = snapshotRepository;
    }

    @Override
    public Optional<PublishedKieDmnSnapshot> findLatestByEngineKey(EngineKey engineKey) {
        return snapshotRepository.findLatestByEngineKey(engineKey)
            .map(KieDmnSnapshot::toPublishedView);
    }

    @Override
    public Optional<PublishedKieDmnSnapshot> findByEngineKeyAndVersion(EngineKey engineKey, int versionNumber) {
        return snapshotRepository.findByEngineKeyAndVersion(engineKey, versionNumber)
            .map(KieDmnSnapshot::toPublishedView);
    }
}
