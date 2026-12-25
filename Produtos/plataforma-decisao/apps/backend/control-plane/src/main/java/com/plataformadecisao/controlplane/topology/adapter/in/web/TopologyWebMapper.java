package com.plataformadecisao.controlplane.topology.adapter.in.web;

import com.plataformadecisao.controlplane.topology.adapter.in.web.dto.EngineTopologyResponse;
import com.plataformadecisao.controlplane.topology.adapter.in.web.dto.InstanceTopologyResponse;
import com.plataformadecisao.controlplane.topology.adapter.in.web.dto.TopologyResponse;
import com.plataformadecisao.controlplane.topology.domain.model.EngineTopologySummary;
import com.plataformadecisao.controlplane.topology.domain.model.InstanceTopologyView;
import com.plataformadecisao.controlplane.topology.domain.model.TopologySnapshot;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * Mapeia modelos de topologia de domínio para os DTOs REST.
 */
@Component
public class TopologyWebMapper {

    public TopologyResponse toResponse(TopologySnapshot snapshot) {
        List<EngineTopologyResponse> engines = snapshot.engines().stream()
            .map(this::toEngineResponse)
            .toList();
        return new TopologyResponse(
            snapshot.evaluatedAt(),
            snapshot.heartbeatTimeoutSeconds(),
            snapshot.totalEngines(),
            snapshot.totalOnlineInstances(),
            snapshot.totalOfflineInstances(),
            snapshot.totalOutOfSyncInstances(),
            snapshot.totalExecutionsLastMinute(),
            engines
        );
    }

    public EngineTopologyResponse toEngineResponse(EngineTopologySummary summary) {
        List<InstanceTopologyResponse> instances = summary.instances().stream()
            .map(this::toInstanceResponse)
            .toList();
        return new EngineTopologyResponse(
            summary.engineType().name(),
            summary.engineKey(),
            summary.engineName(),
            summary.registered(),
            summary.latestPublishedVersion(),
            summary.onlineCount(),
            summary.offlineCount(),
            summary.outOfSyncCount(),
            summary.totalExecutionsLastMinute(),
            instances,
            summary.activeExperiment()
        );
    }

    private InstanceTopologyResponse toInstanceResponse(InstanceTopologyView view) {
        return new InstanceTopologyResponse(
            view.instanceId(),
            view.engineType().name(),
            view.engineKey(),
            view.activeVersion(),
            view.connectivityStatus().name(),
            view.syncStatus().name(),
            view.outdated(),
            view.hostAddress(),
            view.startedAt(),
            view.lastHeartbeatAt(),
            view.executionsLastMinute(),
            view.nodeName(),
            view.podNamespace()
        );
    }
}
