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
    long totalExecutionsLastMinute,
    List<InstanceTopologyView> instances,
    ActiveExperimentSummary activeExperiment
) {

    public EngineTopologySummary(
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
        this(
            engineType,
            engineKey,
            engineName,
            registered,
            latestPublishedVersion,
            onlineCount,
            offlineCount,
            outOfSyncCount,
            0L,
            instances,
            null
        );
    }

    public EngineTopologySummary(
        TopologyEngineType engineType,
        String engineKey,
        String engineName,
        boolean registered,
        Integer latestPublishedVersion,
        int onlineCount,
        int offlineCount,
        int outOfSyncCount,
        long totalExecutionsLastMinute,
        List<InstanceTopologyView> instances
    ) {
        this(
            engineType,
            engineKey,
            engineName,
            registered,
            latestPublishedVersion,
            onlineCount,
            offlineCount,
            outOfSyncCount,
            totalExecutionsLastMinute,
            instances,
            null
        );
    }

    public EngineTopologySummary {
        engineType = engineType == null ? TopologyEngineType.NATIVE : engineType;
        Objects.requireNonNull(engineKey);
        if (totalExecutionsLastMinute < 0L) {
            totalExecutionsLastMinute = 0L;
        }
        instances = instances == null ? List.of() : List.copyOf(instances);
    }

    public record ActiveExperimentSummary(
        String experimentId,
        String mode,
        int championVersion,
        int challengerVersion,
        int challengerPercentage
    ) {
    }
}
