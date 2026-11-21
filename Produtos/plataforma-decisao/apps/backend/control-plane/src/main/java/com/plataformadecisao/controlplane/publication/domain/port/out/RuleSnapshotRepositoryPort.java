package com.plataformadecisao.controlplane.publication.domain.port.out;

import com.plataformadecisao.controlplane.publication.domain.model.PublishedVersionsPage;
import com.plataformadecisao.controlplane.publication.domain.model.RuleSnapshot;
import com.plataformadecisao.core.engine.EngineKey;
import java.util.Optional;

/**
 * Porta de persistência append-only para snapshots imutáveis publicados (RN-006).
 * Não expõe operações de atualização de regras ou exclusão de snapshots.
 */
public interface RuleSnapshotRepositoryPort {

    RuleSnapshot save(RuleSnapshot snapshot);

    Optional<RuleSnapshot> findById(String id);

    Optional<RuleSnapshot> findLatestByEngineKey(EngineKey engineKey);

    Optional<RuleSnapshot> findByEngineKeyAndVersion(EngineKey engineKey, int versionNumber);

    PublishedVersionsPage findPageByEngineKeyOrderByVersionDesc(EngineKey engineKey, int page, int size);
}
