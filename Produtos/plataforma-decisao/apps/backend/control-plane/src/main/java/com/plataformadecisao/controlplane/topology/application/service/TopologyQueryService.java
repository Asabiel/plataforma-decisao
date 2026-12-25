package com.plataformadecisao.controlplane.topology.application.service;

import com.plataformadecisao.controlplane.engine.domain.exception.EngineNotFoundException;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieEngineNotFoundException;
import com.plataformadecisao.controlplane.topology.domain.model.ConnectivityStatus;
import com.plataformadecisao.controlplane.topology.domain.model.EngineTopologyKey;
import com.plataformadecisao.controlplane.topology.domain.model.EngineTopologySummary;
import com.plataformadecisao.controlplane.topology.domain.model.InstanceTopologyView;
import com.plataformadecisao.controlplane.topology.domain.model.RuntimeInstanceRecord;
import com.plataformadecisao.controlplane.topology.domain.model.TopologyEngineType;
import com.plataformadecisao.controlplane.topology.domain.model.TopologyFilter;
import com.plataformadecisao.controlplane.topology.domain.model.TopologySnapshot;
import com.plataformadecisao.controlplane.topology.domain.port.in.GetTopologyUseCase;
import com.plataformadecisao.controlplane.topology.domain.port.in.ListEngineInstancesUseCase;
import com.plataformadecisao.controlplane.topology.domain.port.out.EngineCatalogPort;
import com.plataformadecisao.controlplane.topology.domain.port.out.EngineCatalogPort.EngineSummaryInfo;
import com.plataformadecisao.controlplane.topology.domain.port.out.RuntimeInstanceRepositoryPort;
import com.plataformadecisao.controlplane.topology.domain.port.out.TopologyExperimentLookupPort;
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
 * Orquestra consultas reativas da topologia consolidada agrupadas por chave composta
 * {@code (engineType, engineKey)} (RN-010, RN-016).
 */
public class TopologyQueryService implements GetTopologyUseCase, ListEngineInstancesUseCase {

    private final EngineCatalogPort engineCatalogPort;
    private final RuntimeInstanceRepositoryPort instanceRepositoryPort;
    private final TopologyStatusCalculator statusCalculator;
    private final Clock clock;
    private TopologyExperimentLookupPort experimentLookup = TopologyExperimentLookupPort.NOOP;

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

    public void setExperimentLookup(TopologyExperimentLookupPort experimentLookup) {
        this.experimentLookup = experimentLookup == null ? TopologyExperimentLookupPort.NOOP : experimentLookup;
    }

    @Override
    public TopologySnapshot getTopology(TopologyFilter filter) {
        TopologyFilter effectiveFilter = filter == null ? TopologyFilter.empty() : filter;
        Instant now = Instant.now(clock);

        Map<EngineTopologyKey, EngineSummaryInfo> catalogByKey = new LinkedHashMap<>();
        for (EngineSummaryInfo info : engineCatalogPort.findAllEngines()) {
            catalogByKey.put(new EngineTopologyKey(info.engineType(), info.engineKey().value()), info);
        }

        Map<EngineTopologyKey, List<RuntimeInstanceRecord>> instancesByKey = new TreeMap<>();
        if (!effectiveFilter.hasInstanceFilters()) {
            for (EngineTopologyKey key : catalogByKey.keySet()) {
                instancesByKey.put(key, new ArrayList<>());
            }
        }
        for (RuntimeInstanceRecord record : instanceRepositoryPort.findAll()) {
            EngineTopologyKey key = new EngineTopologyKey(record.engineType(), record.engineKey().value());
            instancesByKey.computeIfAbsent(key, ignored -> new ArrayList<>()).add(record);
        }

        List<EngineTopologySummary> engineSummaries = new ArrayList<>();
        int totalOnline = 0;
        int totalOffline = 0;
        int totalOutOfSync = 0;
        long totalExecutionsLastMinute = 0L;

        for (Map.Entry<EngineTopologyKey, List<RuntimeInstanceRecord>> entry : instancesByKey.entrySet()) {
            EngineTopologyKey key = entry.getKey();
            if (effectiveFilter.engineType() != null && key.engineType() != effectiveFilter.engineType()) {
                continue;
            }
            if (effectiveFilter.engineKey() != null && !effectiveFilter.engineKey().value().equals(key.engineKey())) {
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
            totalExecutionsLastMinute += summary.totalExecutionsLastMinute();
        }

        return new TopologySnapshot(
            now,
            statusCalculator.heartbeatTimeout().toSeconds(),
            engineSummaries.size(),
            totalOnline,
            totalOffline,
            totalOutOfSync,
            totalExecutionsLastMinute,
            engineSummaries
        );
    }

    @Override
    public EngineTopologySummary listByEngine(EngineKey engineKey) {
        Objects.requireNonNull(engineKey, "O engineKey é obrigatório.");
        EngineSummaryInfo catalogEntry = engineCatalogPort
            .findByEngineTypeAndKey(TopologyEngineType.NATIVE, engineKey)
            .orElseThrow(() -> new EngineNotFoundException(engineKey.value()));
        Instant now = Instant.now(clock);
        List<RuntimeInstanceRecord> records = instanceRepositoryPort
            .findByEngineTypeAndKey(TopologyEngineType.NATIVE, engineKey);
        EngineTopologyKey key = new EngineTopologyKey(TopologyEngineType.NATIVE, engineKey.value());
        return buildSummary(key, catalogEntry, records, now, TopologyFilter.empty());
    }

    @Override
    public EngineTopologySummary listByKieEngine(EngineKey engineKey) {
        Objects.requireNonNull(engineKey, "O engineKey é obrigatório.");
        EngineSummaryInfo catalogEntry = engineCatalogPort
            .findByEngineTypeAndKey(TopologyEngineType.APACHE_KIE_DMN, engineKey)
            .orElseThrow(() -> new KieEngineNotFoundException(engineKey.value()));
        Instant now = Instant.now(clock);
        List<RuntimeInstanceRecord> records = instanceRepositoryPort
            .findByEngineTypeAndKey(TopologyEngineType.APACHE_KIE_DMN, engineKey);
        EngineTopologyKey key = new EngineTopologyKey(TopologyEngineType.APACHE_KIE_DMN, engineKey.value());
        return buildSummary(key, catalogEntry, records, now, TopologyFilter.empty());
    }

    private EngineTopologySummary buildSummary(
        EngineTopologyKey key,
        EngineSummaryInfo catalogEntry,
        List<RuntimeInstanceRecord> records,
        Instant now,
        TopologyFilter filter
    ) {
        boolean registered = catalogEntry != null;
        String engineName = registered ? catalogEntry.name() : key.engineKey();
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
        long totalExecutionsLastMinute = views.stream()
            .mapToLong(InstanceTopologyView::executionsLastMinute)
            .sum();

        return new EngineTopologySummary(
            key.engineType(),
            key.engineKey(),
            engineName,
            registered,
            latestVersion,
            onlineCount,
            offlineCount,
            outOfSyncCount,
            totalExecutionsLastMinute,
            views,
            experimentLookup.findActiveExperiment(key.engineType().name(), key.engineKey()).orElse(null)
        );
    }

    private static boolean matchesFilter(InstanceTopologyView view, TopologyFilter filter) {
        if (filter.status() != null && view.connectivityStatus() != filter.status()) {
            return false;
        }
        return filter.syncStatus() == null || view.syncStatus() == filter.syncStatus();
    }
}
