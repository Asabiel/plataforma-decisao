package com.plataformadecisao.controlplane.topology.domain.model;

import com.plataformadecisao.core.engine.EngineKey;

/**
 * Filtros opcionais para consulta da topologia consolidada ({@code GET /api/v1/topology}).
 */
public record TopologyFilter(
    EngineKey engineKey,
    TopologyEngineType engineType,
    ConnectivityStatus status,
    VersionSyncStatus syncStatus
) {

    public TopologyFilter(EngineKey engineKey, ConnectivityStatus status, VersionSyncStatus syncStatus) {
        this(engineKey, null, status, syncStatus);
    }

    public static TopologyFilter empty() {
        return new TopologyFilter(null, null, null, null);
    }

    public boolean hasInstanceFilters() {
        return status != null || syncStatus != null;
    }
}
