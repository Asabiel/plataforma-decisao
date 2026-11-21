package com.plataformadecisao.runtime.evaluation.domain.port.out;

import com.plataformadecisao.core.engine.EngineKey;
import com.plataformadecisao.runtime.evaluation.domain.model.IncomingRuleSnapshot;
import java.util.Optional;

/**
 * Porta de saída HTTP para obtenção da última versão publicada no Control Plane durante o bootstrap.
 */
public interface BootstrapSnapshotClientPort {

    Optional<IncomingRuleSnapshot> fetchLatestSnapshot(EngineKey engineKey);
}
