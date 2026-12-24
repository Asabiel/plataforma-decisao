package com.plataformadecisao.controlplane.topology.adapter.in.web.dto;

import java.time.Instant;

/**
 * Representação REST de uma instância isolada na topologia do portal.
 */
public record InstanceTopologyResponse(
    String instanceId,
    String engineType,
    String engineKey,
    Integer activeVersion,
    String connectivityStatus,
    String syncStatus,
    boolean outdated,
    String hostAddress,
    Instant startedAt,
    Instant lastHeartbeatAt,
    long executionsLastMinute,
    String nodeName,
    String podNamespace
) {
}
