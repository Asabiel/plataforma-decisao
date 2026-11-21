package com.plataformadecisao.controlplane.topology.domain.port.in;

import com.plataformadecisao.controlplane.topology.domain.model.TopologyFilter;
import com.plataformadecisao.controlplane.topology.domain.model.TopologySnapshot;

/**
 * Caso de uso de leitura para consulta consolidada da topologia de motores e instâncias.
 */
public interface GetTopologyUseCase {

    TopologySnapshot getTopology(TopologyFilter filter);
}
