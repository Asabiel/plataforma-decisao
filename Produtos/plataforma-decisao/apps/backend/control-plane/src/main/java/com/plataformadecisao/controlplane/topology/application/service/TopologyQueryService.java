package com.plataformadecisao.controlplane.topology.application.service;

import com.plataformadecisao.controlplane.engine.domain.exception.EngineNotFoundException;
import com.plataformadecisao.controlplane.topology.domain.model.ConnectivityStatus;
import com.plataformadecisao.controlplane.topology.domain.model.EngineTopologySummary;
import com.plataformadecisao.controlplane.topology.domain.model.InstanceTopologyView;
import com.plataformadecisao.controlplane.topology.domain.model.RuntimeInstanceRecord;
import com.plataformadecisao.controlplane.topology.domain.model.TopologyFilter;
import com.plataformadecisao.controlplane.topology.domain.model.TopologySnapshot;
import com.plataformadecisao.controlplane.topology.domain.port.in.GetTopologyUseCase;
import com.plataformadecisao.controlplane.topology.domain.port.in.ListEngineInstancesUseCase;
import com.plataformadecisao.controlplane.topology.domain.port.out.EngineCatalogPort;
import com.plataformadecisao.controlplane.topology.domain.port.out.EngineCatalogPort.EngineSummaryInfo;
import com.plataformadecisao.controlplane.topology.domain.port.out.RuntimeInstanceRepositoryPort;
import com.plataformadecisao.controlplane.topology.domain.service.TopologyStatusCalculator;
import com.plataformadecisao.core.engine.EngineKey;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

/**
 * Orquestra consultas reativas da topologia consolidada e das instâncias de cada motor (RN-010).
 */
public class TopologyQueryService implements GetTopologyUseCase, ListEngineInstancesUseCase {

    private final EngineCatalogPort engineCatalogPort;
    private final RuntimeInstanceRepositoryPort instanceRepositoryPort;
    private final TopologyStatusCalculator statusCalculator;
    private final Clock clock;

    public TopologyQueryService(
        EngineCatalogPort engineCatalogPort,
        RuntimeInstanceRepositoryPort instanceRepositoryPort,
        TopologyStatusCalculator statusCalculator,
        Clock clock
    ) {
        this.engineCatalogPort = Objects.requireNonNull(engineCatalogPort);
        this.instanceRepositoryPort = Objects.requireNonNull(instanceRepositoryPort);
        this.statusCalculator = Objects.requireNonNull(statusCalculator);
        this.clock = Objects.requireNonNull(clock);
    }

    @Override
    public TopologySnapshot getTopology(TopologyFilter filter) {
        TopologyFilter effectiveFilter = filter == null ? TopologyFilter.empty() : filter;
        Instant now = Instant.now(clock);

        Map<String, EngineSummaryInfo> catalogByKey = new LinkedHashMap<>();
        for (EngineSummaryInfo info : engineCatalogPort.findAllEngines()) {
            catalogByKey.put(info.engineKey().value(), info);
        }

        Map<String, List<RuntimeInstanceRecord>> instancesByKey = new TreeMap<>();
        if (!effectiveFilter.hasInstanceFilters()) {
            for (String key : catalogByKey.keySet()) {
                instancesByKey.put(key, new ArrayList<>());
            }
        }
        for (RuntimeInstanceRecord record : instanceRepositoryPort.findAll()) {
            instancesByKey.computeIfAbsent(record.engineKey().value(), ignored -> new ArrayList<>()).add(record);
        }

        List<EngineTopologySummary> engineSummaries = new ArrayList<>();
        int totalOnline = 0;
        int totalOffline = 0;
        int totalOutOfSync = 0;

        for (Map.Entry<String, List<RuntimeInstanceRecord>> entry : instancesByKey.entrySet()) {
            String key = entry.getKey();
            if (effectiveFilter.engineKey() != null && !effectiveFilter.engineKey().value().equals(key)) {
                continue;
            }
            EngineSummaryInfo catalogEntry = catalogByKey.get(key);
            EngineTopologySummary summary = buildSummary(key, catalogEntry, entry.getValue(), now, effectiveFilter);
            if (effectiveFilter.hasInstanceFilters() && summary.instances().isEmpty()) {
                continue;
            }
            engineSummaries.add(summary);
            totalOnline += summary.onlineCount();
            totalOffline += summary.offlineCount();
            totalOutOfSync += summary.outOfSyncCount();
        }

        return new TopologySnapshot(
            now,
            statusCalculator.heartbeatTimeout().toSeconds(),
            engineSummaries.size(),
            totalOnline,
            totalOffline,
            totalOutOfSync,
            engineSummaries
        );
    }

    @Override
    public EngineTopologySummary listByEngine(EngineKey engineKey) {
        Objects.requireNonNull(engineKey, "O engineKey é obrigatório.");
        EngineSummaryInfo catalogEntry = engineCatalogPort.findByEngineKey(engineKey)
            .orElseThrow(() -> new EngineNotFoundException(engineKey.value()));
        Instant now = Instant.now(clock);
        List<RuntimeInstanceRecord> records = instanceRepositoryPort.findByEngineKey(engineKey);
        return buildSummary(engineKey.value(), catalogEntry, records, now, TopologyFilter.empty());
    }

    private EngineTopologySummary buildSummary(
        String engineKey,
        EngineSummaryInfo catalogEntry,
        List<RuntimeInstanceRecord> records,
        Instant now,
        TopologyFilter filter
    ) {
        boolean registered = catalogEntry != null;
        String engineName = registered ? catalogEntry.name() : engineKey;
        Integer latestVersion = registered ? catalogEntry.latestPublishedVersion() : null;

        List<InstanceTopologyView> views = records.stream()
            .map(rec -> statusCalculator.toView(rec, latestVersion, now))
            .filter(view -> matchesFilter(view, filter))
            .sorted(Comparator.comparing(InstanceTopologyView::instanceId))
            .toList();

        int onlineCount = (int) views.stream()
            .filter(v -> v.connectivityStatus() == ConnectivityStatus.ONLINE)
            .count();
        int offlineCount = views.size() - onlineCount;
        int outOfSyncCount = (int) views.stream().filter(InstanceTopologyView::outdated).count();

        return new EngineTopologySummary(
            engineKey,
            engineName,
            registered,
            latestVersion,
            onlineCount,
            offlineCount,
            outOfSyncCount,
            views
        );
    }

    private static boolean matchesFilter(InstanceTopologyView view, TopologyFilter filter) {
        if (filter.status() != null && view.connectivityStatus() != filter.status()) {
            return false;
        }
        return filter.syncStatus() == null || view.syncStatus() == filter.syncStatus();
    }
}
