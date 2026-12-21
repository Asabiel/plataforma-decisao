package com.plataformadecisao.kieruntime.evaluation.domain.port.out;

import com.plataformadecisao.core.engine.EngineKey;
import com.plataformadecisao.kieruntime.evaluation.domain.model.KieDmnSnapshotCandidate;
import java.util.Optional;

/**
 * Porta de busca HTTP do snapshot DMN mais recente publicado no Control Plane durante o bootstrap.
 */
public interface ControlPlaneKieSnapshotClientPort {

    Optional<KieDmnSnapshotCandidate> fetchLatestSnapshot(EngineKey engineKey);
}
