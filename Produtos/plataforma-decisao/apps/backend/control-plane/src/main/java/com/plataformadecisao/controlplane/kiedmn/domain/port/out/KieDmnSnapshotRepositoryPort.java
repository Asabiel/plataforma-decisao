package com.plataformadecisao.controlplane.kiedmn.domain.port.out;

import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnSnapshot;
import com.plataformadecisao.controlplane.kiedmn.domain.model.PublishedKieVersionsPage;
import com.plataformadecisao.core.engine.EngineKey;
import java.util.Optional;

/**
 * Porta de saída append-only para persistência e leitura de snapshots em {@code kie_snapshots}.
 */
public interface KieDmnSnapshotRepositoryPort {

    KieDmnSnapshot save(KieDmnSnapshot snapshot);

    Optional<KieDmnSnapshot> findById(String id);

    Optional<KieDmnSnapshot> findLatestByEngineKey(EngineKey engineKey);

    Optional<KieDmnSnapshot> findByEngineKeyAndVersion(EngineKey engineKey, int versionNumber);

    PublishedKieVersionsPage findPageByEngineKeyOrderByVersionDesc(EngineKey engineKey, int page, int size);
}
