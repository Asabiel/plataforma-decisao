package com.plataformadecisao.controlplane.publication.adapter.out.persistence;

import com.plataformadecisao.controlplane.publication.domain.model.RuleSnapshot;
import com.plataformadecisao.controlplane.publication.domain.port.out.RuleSnapshotRepositoryPort;
import com.plataformadecisao.controlplane.sandbox.domain.model.PublishedRuleSnapshot;
import com.plataformadecisao.controlplane.sandbox.domain.port.out.PublishedSnapshotReaderPort;
import com.plataformadecisao.core.engine.EngineKey;
import java.util.Optional;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

/**
 * Integra o contexto {@code sandbox} (US-003) ao repositório real de snapshots publicados (US-004).
 */
@Component
@Primary
public class MongoPublishedSnapshotReaderAdapter implements PublishedSnapshotReaderPort {

    private final RuleSnapshotRepositoryPort snapshotRepository;

    public MongoPublishedSnapshotReaderAdapter(RuleSnapshotRepositoryPort snapshotRepository) {
        this.snapshotRepository = snapshotRepository;
    }

    @Override
    public Optional<PublishedRuleSnapshot> findLatestByEngineKey(EngineKey engineKey) {
        return snapshotRepository.findLatestByEngineKey(engineKey)
            .map(MongoPublishedSnapshotReaderAdapter::toPublishedRuleSnapshot);
    }

    @Override
    public Optional<PublishedRuleSnapshot> findByEngineKeyAndVersion(EngineKey engineKey, int versionNumber) {
        return snapshotRepository.findByEngineKeyAndVersion(engineKey, versionNumber)
            .map(MongoPublishedSnapshotReaderAdapter::toPublishedRuleSnapshot);
    }

    private static PublishedRuleSnapshot toPublishedRuleSnapshot(RuleSnapshot snapshot) {
        return new PublishedRuleSnapshot(
            snapshot.engineKey(),
            snapshot.versionNumber(),
            snapshot.contractSnapshot(),
            snapshot.ruleDefinition()
        );
    }
}
