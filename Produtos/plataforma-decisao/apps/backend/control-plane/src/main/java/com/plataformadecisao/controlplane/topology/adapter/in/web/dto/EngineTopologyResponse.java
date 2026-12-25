package com.plataformadecisao.controlplane.topology.adapter.in.web.dto;

import com.plataformadecisao.controlplane.topology.domain.model.EngineTopologySummary.ActiveExperimentSummary;
import java.util.List;

/**
 * Visão agrupada de um motor e suas instâncias em execução, discriminada por {@code engineType}.
 */
public record EngineTopologyResponse(
    String engineType,
    String engineKey,
    String engineName,
    boolean registered,
    Integer latestPublishedVersion,
    int onlineCount,
    int offlineCount,
    int outOfSyncCount,
    long totalExecutionsLastMinute,
    List<InstanceTopologyResponse> instances,
    ActiveExperimentSummary activeExperiment
) {
    public EngineTopologyResponse(
        String engineType,
        String engineKey,
        String engineName,
        boolean registered,
        Integer latestPublishedVersion,
        int onlineCount,
        int offlineCount,
        int outOfSyncCount,
        long totalExecutionsLastMinute,
        List<InstanceTopologyResponse> instances
    ) {
        this(engineType, engineKey, engineName, registered, latestPublishedVersion,
            onlineCount, offlineCount, outOfSyncCount, totalExecutionsLastMinute, instances, null);
    }
}
