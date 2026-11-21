package com.plataformadecisao.controlplane.topology.domain.model;

import java.util.List;
import java.util.Objects;

/**
 * Resumo da topologia agrupada por motor de decisão (CA-02, RN-010).
 */
public record EngineTopologySummary(
    String engineKey,
    String engineName,
    boolean registered,
    Integer latestPublishedVersion,
    int onlineCount,
    int offlineCount,
    int outOfSyncCount,
    List<InstanceTopologyView> instances
) {

    public EngineTopologySummary {
        Objects.requireNonNull(engineKey);
        instances = instances == null ? List.of() : List.copyOf(instances);
    }
}
