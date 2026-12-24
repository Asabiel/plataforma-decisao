package com.plataformadecisao.controlplane.topology.domain.service;

import com.plataformadecisao.controlplane.topology.domain.model.ConnectivityStatus;
import com.plataformadecisao.controlplane.topology.domain.model.InstanceTopologyView;
import com.plataformadecisao.controlplane.topology.domain.model.RuntimeInstanceRecord;
import com.plataformadecisao.controlplane.topology.domain.model.VersionSyncStatus;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;

/**
 * Serviço de domínio puro que calcula conectividade ({@code ONLINE}/{@code OFFLINE}) e sincronia
 * de versão ({@code SYNCHRONIZED}/{@code OUT_OF_SYNC}/{@code NO_PUBLISHED_VERSION}) segundo a RN-010.
 */
public class TopologyStatusCalculator {

    private final Duration heartbeatTimeout;

    public TopologyStatusCalculator(Duration heartbeatTimeout) {
        Objects.requireNonNull(heartbeatTimeout, "O timeout de heartbeat é obrigatório.");
        if (heartbeatTimeout.isNegative() || heartbeatTimeout.isZero()) {
            throw new IllegalArgumentException("O timeout de heartbeat deve ser positivo.");
        }
        this.heartbeatTimeout = heartbeatTimeout;
    }

    public Duration heartbeatTimeout() {
        return heartbeatTimeout;
    }

    public ConnectivityStatus evaluateConnectivity(Instant lastHeartbeatAt, Instant now) {
        Objects.requireNonNull(lastHeartbeatAt, "O timestamp lastHeartbeatAt é obrigatório.");
        Objects.requireNonNull(now, "O instante de referência now é obrigatório.");
        Instant cutoff = now.minus(heartbeatTimeout);
        return !lastHeartbeatAt.isBefore(cutoff) ? ConnectivityStatus.ONLINE : ConnectivityStatus.OFFLINE;
    }

    public VersionSyncStatus evaluateSyncStatus(Integer activeVersion, Integer latestPublishedVersion) {
        if (latestPublishedVersion == null) {
            return VersionSyncStatus.NO_PUBLISHED_VERSION;
        }
        return Objects.equals(activeVersion, latestPublishedVersion)
            ? VersionSyncStatus.SYNCHRONIZED
            : VersionSyncStatus.OUT_OF_SYNC;
    }

    public InstanceTopologyView toView(
        RuntimeInstanceRecord record,
        Integer latestPublishedVersion,
        Instant evaluatedAt
    ) {
        ConnectivityStatus connectivity = evaluateConnectivity(record.lastHeartbeatAt(), evaluatedAt);
        VersionSyncStatus syncStatus = evaluateSyncStatus(record.activeVersion(), latestPublishedVersion);
        boolean outdated = syncStatus == VersionSyncStatus.OUT_OF_SYNC;
        long visibleExecutions = connectivity == ConnectivityStatus.ONLINE
            ? Math.max(0L, record.executionsLastMinute())
            : 0L;
        return new InstanceTopologyView(
            record.instanceId(),
            record.engineType(),
            record.engineKey().value(),
            record.activeVersion(),
            connectivity,
            syncStatus,
            outdated,
            record.startedAt(),
            record.lastHeartbeatAt(),
            record.hostAddress(),
            visibleExecutions,
            record.nodeName(),
            record.podNamespace()
        );
    }
}
