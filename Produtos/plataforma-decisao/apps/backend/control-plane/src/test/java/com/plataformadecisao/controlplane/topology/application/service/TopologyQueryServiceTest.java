package com.plataformadecisao.controlplane.topology.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.plataformadecisao.controlplane.engine.domain.exception.EngineNotFoundException;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieEngineNotFoundException;
import com.plataformadecisao.controlplane.topology.domain.model.ConnectivityStatus;
import com.plataformadecisao.controlplane.topology.domain.model.EngineTopologySummary;
import com.plataformadecisao.controlplane.topology.domain.model.RuntimeInstanceRecord;
import com.plataformadecisao.controlplane.topology.domain.model.TopologyEngineType;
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
    void shouldAggregateBothDomainsWithoutCollisionOnHomonymousEngineKeys() {
        EngineKey sharedKey = new EngineKey("motor-comum");
        EngineKey vazioKey = new EngineKey("motor-sem-instancias");
        EngineKey orfaoKey = new EngineKey("motor-nao-cadastrado");

        when(engineCatalogPort.findAllEngines()).thenReturn(List.of(
            new EngineSummaryInfo(TopologyEngineType.NATIVE, sharedKey, "Motor Nativo Comum", 3),
            new EngineSummaryInfo(TopologyEngineType.APACHE_KIE_DMN, sharedKey, "Motor DMN Comum", 2),
            new EngineSummaryInfo(TopologyEngineType.NATIVE, vazioKey, "Motor Sem Réplica", 1)
        ));
        when(instanceRepositoryPort.findAll()).thenReturn(List.of(
            RuntimeInstanceRecord.fromHeartbeat(TopologyEngineType.NATIVE, sharedKey, "replica-1", 2, STARTED, NOW.minusSeconds(10), "10.0.0.2", 40L, "node-1", "prod"),
            RuntimeInstanceRecord.fromHeartbeat(TopologyEngineType.APACHE_KIE_DMN, sharedKey, "replica-1", 2, STARTED, NOW.minusSeconds(5), "10.0.0.3", 60L, "node-2", "prod"),
            RuntimeInstanceRecord.fromHeartbeat(TopologyEngineType.NATIVE, orfaoKey, "orfao-01", 1, STARTED, NOW.minusSeconds(45), null, 999L, null, null)
        ));

        TopologySnapshot all = service.getTopology(null);
        assertThat(all.totalEngines()).isEqualTo(4);
        assertThat(all.totalOnlineInstances()).isEqualTo(2);
        assertThat(all.totalOfflineInstances()).isEqualTo(1);
        assertThat(all.totalOutOfSyncInstances()).isEqualTo(1);
        assertThat(all.totalExecutionsLastMinute()).isEqualTo(100L);

        TopologySnapshot onlyKie = service.getTopology(
            new TopologyFilter(null, TopologyEngineType.APACHE_KIE_DMN, null, null)
        );
        assertThat(onlyKie.totalEngines()).isEqualTo(1);
        assertThat(onlyKie.totalExecutionsLastMinute()).isEqualTo(60L);
        assertThat(onlyKie.engines().getFirst().engineType()).isEqualTo(TopologyEngineType.APACHE_KIE_DMN);
        assertThat(onlyKie.engines().getFirst().engineName()).isEqualTo("Motor DMN Comum");
        assertThat(onlyKie.engines().getFirst().totalExecutionsLastMinute()).isEqualTo(60L);

        TopologySnapshot filtered = service.getTopology(
            new TopologyFilter(null, null, ConnectivityStatus.ONLINE, VersionSyncStatus.OUT_OF_SYNC)
        );
        assertThat(filtered.totalEngines()).isEqualTo(1);
        assertThat(filtered.engines().getFirst().engineType()).isEqualTo(TopologyEngineType.NATIVE);

        TopologySnapshot byEngine = service.getTopology(new TopologyFilter(vazioKey, null, null));
        assertThat(byEngine.totalEngines()).isEqualTo(1);
        assertThat(byEngine.engines().getFirst().instances()).isEmpty();
    }

    @Test
    void shouldListInstancesSegregatedByEngineTypeOrThrow404() {
        EngineKey sharedKey = new EngineKey("motor-comum");
        EngineKey unknownKey = new EngineKey("motor-inexistente");

        when(engineCatalogPort.findByEngineTypeAndKey(TopologyEngineType.NATIVE, sharedKey))
            .thenReturn(Optional.of(new EngineSummaryInfo(TopologyEngineType.NATIVE, sharedKey, "Nativo", 2)));
        when(instanceRepositoryPort.findByEngineTypeAndKey(TopologyEngineType.NATIVE, sharedKey)).thenReturn(List.of(
            RuntimeInstanceRecord.fromHeartbeat(TopologyEngineType.NATIVE, sharedKey, "n-1", 2, STARTED, NOW.minusSeconds(2), null)
        ));
        when(engineCatalogPort.findByEngineTypeAndKey(TopologyEngineType.APACHE_KIE_DMN, sharedKey))
            .thenReturn(Optional.of(new EngineSummaryInfo(TopologyEngineType.APACHE_KIE_DMN, sharedKey, "KIE", 5)));
        when(instanceRepositoryPort.findByEngineTypeAndKey(TopologyEngineType.APACHE_KIE_DMN, sharedKey)).thenReturn(List.of(
            RuntimeInstanceRecord.fromHeartbeat(TopologyEngineType.APACHE_KIE_DMN, sharedKey, "k-1", 4, STARTED, NOW.minusSeconds(2), null)
        ));
        when(engineCatalogPort.findByEngineTypeAndKey(TopologyEngineType.NATIVE, unknownKey)).thenReturn(Optional.empty());
        when(engineCatalogPort.findByEngineTypeAndKey(TopologyEngineType.APACHE_KIE_DMN, unknownKey)).thenReturn(Optional.empty());

        EngineTopologySummary nativeSummary = service.listByEngine(sharedKey);
        assertThat(nativeSummary.engineType()).isEqualTo(TopologyEngineType.NATIVE);
        assertThat(nativeSummary.onlineCount()).isEqualTo(1);
        assertThat(nativeSummary.outOfSyncCount()).isZero();

        EngineTopologySummary kieSummary = service.listByKieEngine(sharedKey);
        assertThat(kieSummary.engineType()).isEqualTo(TopologyEngineType.APACHE_KIE_DMN);
        assertThat(kieSummary.onlineCount()).isEqualTo(1);
        assertThat(kieSummary.outOfSyncCount()).isEqualTo(1);

        assertThatThrownBy(() -> service.listByEngine(unknownKey))
            .isInstanceOf(EngineNotFoundException.class);
        assertThatThrownBy(() -> service.listByKieEngine(unknownKey))
            .isInstanceOf(KieEngineNotFoundException.class);
    }
}
