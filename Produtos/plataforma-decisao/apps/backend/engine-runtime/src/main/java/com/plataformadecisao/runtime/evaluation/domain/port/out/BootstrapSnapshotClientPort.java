package com.plataformadecisao.runtime.evaluation.domain.port.out;

import com.plataformadecisao.core.engine.EngineKey;
import com.plataformadecisao.core.experiment.ExperimentPolicy;
import com.plataformadecisao.runtime.evaluation.domain.model.IncomingRuleSnapshot;
import java.util.Optional;

/**
 * Porta de saída HTTP para obtenção de snapshots publicados e experimento ativo no Control Plane.
 */
public interface BootstrapSnapshotClientPort {

    Optional<IncomingRuleSnapshot> fetchLatestSnapshot(EngineKey engineKey);

    default Optional<IncomingRuleSnapshot> fetchSnapshotByVersion(EngineKey engineKey, int versionNumber) {
        return Optional.empty();
    }

    default Optional<ExperimentPolicy> fetchActiveExperiment(EngineKey engineKey) {
        return Optional.empty();
    }
}
