package com.plataformadecisao.controlplane.topology.domain.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.plataformadecisao.controlplane.topology.domain.model.ConnectivityStatus;
import com.plataformadecisao.controlplane.topology.domain.model.EngineTopologyKey;
import com.plataformadecisao.controlplane.topology.domain.model.InstanceTopologyView;
import com.plataformadecisao.controlplane.topology.domain.model.RuntimeInstanceRecord;
import com.plataformadecisao.controlplane.topology.domain.model.TopologyEngineType;
import com.plataformadecisao.controlplane.topology.domain.model.VersionSyncStatus;
import com.plataformadecisao.core.engine.EngineKey;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class TopologyStatusCalculatorTest {

    private static final Instant NOW = Instant.parse("2026-11-21T15:05:00Z");
    private static final Instant STARTED = Instant.parse("2026-11-21T14:00:00Z");
    private final TopologyStatusCalculator calculator = new TopologyStatusCalculator(Duration.ofSeconds(30));

    @Test
    void shouldValidateConstructorTimeoutAndTopologyEngineTypeHelpers() {
        assertThatThrownBy(() -> new TopologyStatusCalculator(null))
            .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new TopologyStatusCalculator(Duration.ZERO))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new TopologyStatusCalculator(Duration.ofSeconds(-5)))
            .isInstanceOf(IllegalArgumentException.class);
        assertThat(calculator.heartbeatTimeout()).isEqualTo(Duration.ofSeconds(30));

        assertThat(TopologyEngineType.fromRawOrDefault(null)).isEqualTo(TopologyEngineType.NATIVE);
        assertThat(TopologyEngineType.fromRawOrDefault("  ")).isEqualTo(TopologyEngineType.NATIVE);
        assertThat(TopologyEngineType.fromRawOrDefault("native")).isEqualTo(TopologyEngineType.NATIVE);
        assertThat(TopologyEngineType.fromRawOrDefault("apache_kie_dmn")).isEqualTo(TopologyEngineType.APACHE_KIE_DMN);
        assertThatThrownBy(() -> TopologyEngineType.fromRawOrDefault("DROOLS"))
            .isInstanceOf(IllegalArgumentException.class);

        EngineTopologyKey k1 = new EngineTopologyKey(TopologyEngineType.APACHE_KIE_DMN, "motor-a");
        EngineTopologyKey k2 = new EngineTopologyKey(TopologyEngineType.NATIVE, "motor-a");
        EngineTopologyKey k3 = new EngineTopologyKey(TopologyEngineType.NATIVE, "motor-b");
        assertThat(k1.compareTo(k2)).isNegative();
        assertThat(k2.compareTo(k3)).isNegative();
        assertThatThrownBy(() -> new EngineTopologyKey(TopologyEngineType.NATIVE, " "))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @ParameterizedTest
    @CsvSource({
        "3, 29, 3, ONLINE, SYNCHRONIZED, false",
        "3, 30, 3, ONLINE, SYNCHRONIZED, false",
        "3, 31, 3, OFFLINE, SYNCHRONIZED, false",
        "2, 10, 3, ONLINE, OUT_OF_SYNC, true",
        "2, 45, 3, OFFLINE, OUT_OF_SYNC, true",
        ", 5, 3, ONLINE, OUT_OF_SYNC, true",
        ", 5, , ONLINE, NO_PUBLISHED_VERSION, false",
        "1, 10, , ONLINE, NO_PUBLISHED_VERSION, false"
    })
    void shouldClassifyExactTimeoutBoundariesAndVersionSyncMatrix(
        Integer activeVersion,
        long secondsAgo,
        Integer latestPublishedVersion,
        ConnectivityStatus expectedConnectivity,
        VersionSyncStatus expectedSync,
        boolean expectedOutdated
    ) {
        RuntimeInstanceRecord record = RuntimeInstanceRecord.fromHeartbeat(
            TopologyEngineType.APACHE_KIE_DMN,
            new EngineKey("credito-scorecard-dmn"),
            "kie-01",
            activeVersion,
            STARTED,
            NOW.minusSeconds(secondsAgo),
            " 172.18.0.10 "
        );

        InstanceTopologyView view = calculator.toView(record, latestPublishedVersion, NOW);

        assertThat(view.engineType()).isEqualTo(TopologyEngineType.APACHE_KIE_DMN);
        assertThat(view.connectivityStatus()).isEqualTo(expectedConnectivity);
        assertThat(view.syncStatus()).isEqualTo(expectedSync);
        assertThat(view.outdated()).isEqualTo(expectedOutdated);
        assertThat(view.hostAddress()).isEqualTo("172.18.0.10");
        assertThat(record.id()).isEqualTo("APACHE_KIE_DMN:credito-scorecard-dmn:kie-01");
    }

    @Test
    void shouldValidateRuntimeInstanceRecordInvariants() {
        EngineKey key = new EngineKey("elegibilidade-credito");
        assertThatThrownBy(() -> RuntimeInstanceRecord.fromHeartbeat(key, "  ", 1, STARTED, NOW, null))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> RuntimeInstanceRecord.fromHeartbeat(key, "a".repeat(121), 1, STARTED, NOW, null))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> RuntimeInstanceRecord.fromHeartbeat(key, "pod-1", 0, STARTED, NOW, null))
            .isInstanceOf(IllegalArgumentException.class);

        RuntimeInstanceRecord custom = new RuntimeInstanceRecord(
            "  custom-id ", null, key, "pod-1", null, STARTED, NOW, "  "
        );
        assertThat(custom.id()).isEqualTo("custom-id");
        assertThat(custom.engineType()).isEqualTo(TopologyEngineType.NATIVE);
        assertThat(custom.hostAddress()).isNull();
        assertThat(custom.executionsLastMinute()).isZero();
    }

    @Test
    void shouldZeroExecutionsLastMinuteWhenOfflineAndPreserveWhenOnlineWithNodeMetadata() {
        EngineKey key = new EngineKey("credito-scorecard-dmn");
        RuntimeInstanceRecord online = RuntimeInstanceRecord.fromHeartbeat(
            TopologyEngineType.APACHE_KIE_DMN, key, "kie-1", 2, STARTED, NOW.minusSeconds(10),
            "10.0.0.8", 88L, "k8s-node-a", "prod"
        );
        RuntimeInstanceRecord offline = RuntimeInstanceRecord.fromHeartbeat(
            TopologyEngineType.APACHE_KIE_DMN, key, "kie-2", 2, STARTED, NOW.minusSeconds(40),
            "10.0.0.9", 88L, "k8s-node-b", "prod"
        );

        InstanceTopologyView onlineView = calculator.toView(online, 2, NOW);
        assertThat(onlineView.executionsLastMinute()).isEqualTo(88L);
        assertThat(onlineView.nodeName()).isEqualTo("k8s-node-a");
        assertThat(onlineView.podNamespace()).isEqualTo("prod");

        InstanceTopologyView offlineView = calculator.toView(offline, 2, NOW);
        assertThat(offlineView.connectivityStatus()).isEqualTo(ConnectivityStatus.OFFLINE);
        assertThat(offlineView.executionsLastMinute()).isZero();
        assertThat(offlineView.nodeName()).isEqualTo("k8s-node-b");

        RuntimeInstanceRecord clamped = RuntimeInstanceRecord.fromHeartbeat(
            TopologyEngineType.NATIVE, key, "pod-1", 1, STARTED, NOW, null, -1L, null, null
        );
        assertThat(clamped.executionsLastMinute()).isZero();
    }
}
