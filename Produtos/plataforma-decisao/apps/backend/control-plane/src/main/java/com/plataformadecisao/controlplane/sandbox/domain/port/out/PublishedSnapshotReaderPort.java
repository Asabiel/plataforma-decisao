package com.plataformadecisao.controlplane.sandbox.domain.port.out;

import com.plataformadecisao.controlplane.sandbox.domain.model.PublishedRuleSnapshot;
import com.plataformadecisao.core.engine.EngineKey;
import java.util.Optional;

/**
 * Porta de saída somente leitura para obtenção de snapshots publicados de regras (US-003 / US-004).
 */
public interface PublishedSnapshotReaderPort {

    Optional<PublishedRuleSnapshot> findLatestByEngineKey(EngineKey engineKey);

    Optional<PublishedRuleSnapshot> findByEngineKeyAndVersion(EngineKey engineKey, int versionNumber);
}
