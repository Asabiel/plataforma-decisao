package com.plataformadecisao.controlplane.topology.domain.model;

import java.time.Instant;
import java.util.Objects;

/**
 * Visão calculada de conectividade e sincronização de versão para uma instância de execução (RN-010).
 */
public record InstanceTopologyView(
    String instanceId,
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
        Objects.requireNonNull(engineKey);
        Objects.requireNonNull(connectivityStatus);
        Objects.requireNonNull(syncStatus);
        Objects.requireNonNull(startedAt);
        Objects.requireNonNull(lastHeartbeatAt);
    }
}
