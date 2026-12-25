package com.plataformadecisao.kieruntime.evaluation.domain.port.out;

import com.plataformadecisao.core.engine.EngineKey;
import com.plataformadecisao.core.experiment.ExperimentPolicy;
import com.plataformadecisao.kieruntime.evaluation.domain.model.KieDmnSnapshotCandidate;
import java.util.Optional;

/**
 * Porta de busca HTTP de snapshots DMN publicados e experimento ativo no Control Plane.
 */
public interface ControlPlaneKieSnapshotClientPort {

    Optional<KieDmnSnapshotCandidate> fetchLatestSnapshot(EngineKey engineKey);

    default Optional<KieDmnSnapshotCandidate> fetchSnapshotByVersion(EngineKey engineKey, int versionNumber) {
        return Optional.empty();
    }

    default Optional<ExperimentPolicy> fetchActiveExperiment(EngineKey engineKey) {
        return Optional.empty();
    }
}
