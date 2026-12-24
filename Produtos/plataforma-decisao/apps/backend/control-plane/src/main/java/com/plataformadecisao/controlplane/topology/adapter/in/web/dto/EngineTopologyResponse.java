package com.plataformadecisao.controlplane.topology.adapter.in.web.dto;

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
    List<InstanceTopologyResponse> instances
) {
}
