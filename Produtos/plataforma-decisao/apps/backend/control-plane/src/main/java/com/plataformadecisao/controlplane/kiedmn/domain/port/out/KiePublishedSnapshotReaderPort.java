package com.plataformadecisao.controlplane.kiedmn.domain.port.out;

import com.plataformadecisao.controlplane.kiedmn.domain.model.PublishedKieDmnSnapshot;
import com.plataformadecisao.core.engine.EngineKey;
import java.util.Optional;

/**
 * Porta de saída para leitura de snapshots publicados de motores Apache KIE DMN.
 */
public interface KiePublishedSnapshotReaderPort {

    Optional<PublishedKieDmnSnapshot> findLatestByEngineKey(EngineKey engineKey);

    Optional<PublishedKieDmnSnapshot> findByEngineKeyAndVersion(EngineKey engineKey, int versionNumber);
}
