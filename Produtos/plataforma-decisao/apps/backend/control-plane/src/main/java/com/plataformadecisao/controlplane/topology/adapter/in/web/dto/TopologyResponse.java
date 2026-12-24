package com.plataformadecisao.controlplane.topology.adapter.in.web.dto;

import java.time.Instant;
import java.util.List;

/**
 * Resposta consolidada de topologia exposta em {@code GET /api/v1/topology}.
 */
public record TopologyResponse(
    Instant evaluatedAt,
    long heartbeatTimeoutSeconds,
    int totalEngines,
    int totalOnlineInstances,
    int totalOfflineInstances,
    int totalOutOfSyncInstances,
    long totalExecutionsLastMinute,
    List<EngineTopologyResponse> engines
) {
}
