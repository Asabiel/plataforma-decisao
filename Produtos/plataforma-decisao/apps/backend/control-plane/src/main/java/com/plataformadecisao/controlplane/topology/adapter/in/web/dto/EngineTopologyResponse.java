package com.plataformadecisao.controlplane.topology.adapter.in.web.dto;

import java.util.List;

/**
 * Visão agrupada de um motor e suas instâncias em execução.
 */
public record EngineTopologyResponse(
    String engineKey,
    String engineName,
    boolean registered,
    Integer latestPublishedVersion,
    int onlineCount,
    int offlineCount,
    int outOfSyncCount,
    List<InstanceTopologyResponse> instances
) {
}
