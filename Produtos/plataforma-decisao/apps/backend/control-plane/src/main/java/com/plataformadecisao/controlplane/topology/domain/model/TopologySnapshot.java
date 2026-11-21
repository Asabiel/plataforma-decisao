package com.plataformadecisao.controlplane.topology.domain.model;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

/**
 * Fotografia consolidada da topologia de todas as instâncias isoladas no instante da consulta.
 */
public record TopologySnapshot(
    Instant evaluatedAt,
    long heartbeatTimeoutSeconds,
    int totalEngines,
    int totalOnlineInstances,
    int totalOfflineInstances,
    int totalOutOfSyncInstances,
    List<EngineTopologySummary> engines
) {

    public TopologySnapshot {
        Objects.requireNonNull(evaluatedAt);
        engines = engines == null ? List.of() : List.copyOf(engines);
    }
}
