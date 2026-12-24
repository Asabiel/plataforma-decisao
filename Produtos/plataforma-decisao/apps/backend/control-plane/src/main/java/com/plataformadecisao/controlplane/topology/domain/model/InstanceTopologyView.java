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
    String hostAddress,
    long executionsLastMinute,
    String nodeName,
    String podNamespace
) {

    public InstanceTopologyView(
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
        this(
            instanceId,
            engineType,
            engineKey,
            activeVersion,
            connectivityStatus,
            syncStatus,
            outdated,
            startedAt,
            lastHeartbeatAt,
            hostAddress,
            0L,
            null,
            null
        );
    }

    public InstanceTopologyView {
        Objects.requireNonNull(instanceId);
        engineType = engineType == null ? TopologyEngineType.NATIVE : engineType;
        Objects.requireNonNull(engineKey);
        Objects.requireNonNull(connectivityStatus);
        Objects.requireNonNull(syncStatus);
        Objects.requireNonNull(startedAt);
        Objects.requireNonNull(lastHeartbeatAt);
        if (executionsLastMinute < 0L) {
            executionsLastMinute = 0L;
        }
        nodeName = (nodeName == null || nodeName.isBlank()) ? null : nodeName.trim();
        podNamespace = (podNamespace == null || podNamespace.isBlank()) ? null : podNamespace.trim();
    }
}
