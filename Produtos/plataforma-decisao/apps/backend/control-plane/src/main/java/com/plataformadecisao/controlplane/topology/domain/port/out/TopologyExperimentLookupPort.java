package com.plataformadecisao.controlplane.topology.domain.port.out;

import com.plataformadecisao.controlplane.topology.domain.model.EngineTopologySummary.ActiveExperimentSummary;
import java.util.Optional;

/**
 * Consulta leve do experimento ativo para enriquecer cards da Topologia (US-022).
 */
public interface TopologyExperimentLookupPort {

    TopologyExperimentLookupPort NOOP = (engineType, engineKey) -> Optional.empty();

    Optional<ActiveExperimentSummary> findActiveExperiment(String engineType, String engineKey);
}
