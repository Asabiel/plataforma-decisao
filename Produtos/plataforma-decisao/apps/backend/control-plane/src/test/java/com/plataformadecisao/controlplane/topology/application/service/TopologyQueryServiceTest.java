package com.plataformadecisao.controlplane.topology.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.plataformadecisao.controlplane.engine.domain.exception.EngineNotFoundException;
import com.plataformadecisao.controlplane.topology.domain.model.ConnectivityStatus;
import com.plataformadecisao.controlplane.topology.domain.model.EngineTopologySummary;
import com.plataformadecisao.controlplane.topology.domain.model.RuntimeInstanceRecord;
import com.plataformadecisao.controlplane.topology.domain.model.TopologyFilter;
import com.plataformadecisao.controlplane.topology.domain.model.TopologySnapshot;
import com.plataformadecisao.controlplane.topology.domain.model.VersionSyncStatus;
import com.plataformadecisao.controlplane.topology.domain.port.out.EngineCatalogPort;
import com.plataformadecisao.controlplane.topology.domain.port.out.EngineCatalogPort.EngineSummaryInfo;
import com.plataformadecisao.controlplane.topology.domain.port.out.RuntimeInstanceRepositoryPort;
import com.plataformadecisao.controlplane.topology.domain.service.TopologyStatusCalculator;
import com.plataformadecisao.core.engine.EngineKey;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class TopologyQueryServiceTest {

    private static final Instant NOW = Instant.parse("2026-11-21T15:10:00Z");
    private static final Instant STARTED = Instant.parse("2026-11-21T14:00:00Z");

    private EngineCatalogPort engineCatalogPort;
    private RuntimeInstanceRepositoryPort instanceRepositoryPort;
    private TopologyQueryService service;

    @BeforeEach
    void setUp() {
        this.engineCatalogPort = mock(EngineCatalogPort.class);
        this.instanceRepositoryPort = mock(RuntimeInstanceRepositoryPort.class);
        this.service = new TopologyQueryService(
            engineCatalogPort,
            instanceRepositoryPort,
            new TopologyStatusCalculator(Duration.ofSeconds(30)),
            Clock.fixed(NOW, ZoneOffset.UTC)
        );
    }

    @Test
    void shouldAggregateRegisteredEnginesOrphanInstancesAndApplyFilters() {
        EngineKey creditoKey = new EngineKey("elegibilidade-credito");
        EngineKey vazioKey = new EngineKey("motor-sem-instancias");
        EngineKey orfaoKey = new EngineKey("motor-nao-cadastrado");

        when(engineCatalogPort.findAllEngines()).thenReturn(List.of(
            new EngineSummaryInfo(creditoKey, "Elegibilidade Crédito", 3),
            new EngineSummaryInfo(vazioKey, "Motor Sem Réplica", 1)
        ));
        when(instanceRepositoryPort.findAll()).thenReturn(List.of(
            RuntimeInstanceRecord.fromHeartbeat(creditoKey, "credito-02", 2, STARTED, NOW.minusSeconds(10), "10.0.0.2"),
            RuntimeInstanceRecord.fromHeartbeat(creditoKey, "credito-01", 3, STARTED, NOW.minusSeconds(5), "10.0.0.1"),
            RuntimeInstanceRecord.fromHeartbeat(orfaoKey, "orfao-01", 1, STARTED, NOW.minusSeconds(45), null)
        ));

        TopologySnapshot all = service.getTopology(null);

        assertThat(all.evaluatedAt()).isEqualTo(NOW);
        assertThat(all.heartbeatTimeoutSeconds()).isEqualTo(30);
        assertThat(all.totalEngines()).isEqualTo(3);
        assertThat(all.totalOnlineInstances()).isEqualTo(2);
        assertThat(all.totalOfflineInstances()).isEqualTo(1);
        assertThat(all.totalOutOfSyncInstances()).isEqualTo(1);

        EngineTopologySummary credito = all.engines().stream()
            .filter(e -> e.engineKey().equals("elegibilidade-credito"))
            .findFirst()
            .orElseThrow();
        assertThat(credito.registered()).isTrue();
        assertThat(credito.instances()).extracting("instanceId").containsExactly("credito-01", "credito-02");

        EngineTopologySummary orfao = all.engines().stream()
            .filter(e -> e.engineKey().equals("motor-nao-cadastrado"))
            .findFirst()
            .orElseThrow();
        assertThat(orfao.registered()).isFalse();
        assertThat(orfao.latestPublishedVersion()).isNull();
        assertThat(orfao.instances().getFirst().syncStatus()).isEqualTo(VersionSyncStatus.NO_PUBLISHED_VERSION);

        TopologySnapshot filtered = service.getTopology(
            new TopologyFilter(null, ConnectivityStatus.ONLINE, VersionSyncStatus.OUT_OF_SYNC)
        );
        assertThat(filtered.totalEngines()).isEqualTo(1);
        assertThat(filtered.totalOnlineInstances()).isEqualTo(1);
        assertThat(filtered.totalOutOfSyncInstances()).isEqualTo(1);
        assertThat(filtered.engines().getFirst().instances()).extracting("instanceId").containsExactly("credito-02");

        TopologySnapshot byEngine = service.getTopology(new TopologyFilter(vazioKey, null, null));
        assertThat(byEngine.totalEngines()).isEqualTo(1);
        assertThat(byEngine.engines().getFirst().instances()).isEmpty();
    }

    @Test
    void shouldListInstancesByRegisteredEngineOrThrow404WhenNotFound() {
        EngineKey creditoKey = new EngineKey("elegibilidade-credito");
        EngineKey unknownKey = new EngineKey("motor-inexistente");

        when(engineCatalogPort.findByEngineKey(creditoKey))
            .thenReturn(Optional.of(new EngineSummaryInfo(creditoKey, "Elegibilidade", 2)));
        when(instanceRepositoryPort.findByEngineKey(creditoKey)).thenReturn(List.of(
            RuntimeInstanceRecord.fromHeartbeat(creditoKey, "credito-1", 2, STARTED, NOW.minusSeconds(2), null)
        ));
        when(engineCatalogPort.findByEngineKey(unknownKey)).thenReturn(Optional.empty());

        EngineTopologySummary summary = service.listByEngine(creditoKey);
        assertThat(summary.onlineCount()).isEqualTo(1);
        assertThat(summary.outOfSyncCount()).isZero();

        assertThatThrownBy(() -> service.listByEngine(unknownKey))
            .isInstanceOf(EngineNotFoundException.class);
    }
}
