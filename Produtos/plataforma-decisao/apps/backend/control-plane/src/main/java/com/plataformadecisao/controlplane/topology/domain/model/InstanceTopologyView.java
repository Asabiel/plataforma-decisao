package com.plataformadecisao.controlplane.topology.domain.model;

import java.time.Instant;
import java.util.Objects;

/**
 * Visão calculada de conectividade e sincronização de versão para uma instância de execução (RN-010, RN-016).
 */
public record InstanceTopologyView(
    String instanceId,
    TopologyEngineType engineType,
    String engineKey,
    Integer activeVersion,
    ConnectivityStatus connectivityStatus,
    VersionSyncStatus syncStatus,
    boolean outdated,
    Instant startedAt,
    Instant lastHeartbeatAt,
    String hostAddress
) {

    public InstanceTopologyView {
        Objects.requireNonNull(instanceId);
        engineType = engineType == null ? TopologyEngineType.NATIVE : engineType;
        Objects.requireNonNull(engineKey);
        Objects.requireNonNull(connectivityStatus);
        Objects.requireNonNull(syncStatus);
        Objects.requireNonNull(startedAt);
        Objects.requireNonNull(lastHeartbeatAt);
    }
}
