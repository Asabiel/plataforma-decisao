package com.plataformadecisao.controlplane.topology.domain.model;

import java.util.List;
import java.util.Objects;

/**
 * Resumo da topologia agrupada por chave composta {@code (engineType, engineKey)} (RN-010, RN-016).
 */
public record EngineTopologySummary(
    TopologyEngineType engineType,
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
        engineType = engineType == null ? TopologyEngineType.NATIVE : engineType;
        Objects.requireNonNull(engineKey);
        instances = instances == null ? List.of() : List.copyOf(instances);
    }
}
