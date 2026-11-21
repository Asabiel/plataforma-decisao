package com.plataformadecisao.controlplane.topology.domain.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.plataformadecisao.controlplane.topology.domain.model.ConnectivityStatus;
import com.plataformadecisao.controlplane.topology.domain.model.InstanceTopologyView;
import com.plataformadecisao.controlplane.topology.domain.model.RuntimeInstanceRecord;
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
    void shouldValidateConstructorTimeout() {
        assertThatThrownBy(() -> new TopologyStatusCalculator(null))
            .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new TopologyStatusCalculator(Duration.ZERO))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new TopologyStatusCalculator(Duration.ofSeconds(-5)))
            .isInstanceOf(IllegalArgumentException.class);
        assertThat(calculator.heartbeatTimeout()).isEqualTo(Duration.ofSeconds(30));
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
            new EngineKey("elegibilidade-credito"),
            "credito-01",
            activeVersion,
            STARTED,
            NOW.minusSeconds(secondsAgo),
            " 172.18.0.10 "
        );

        InstanceTopologyView view = calculator.toView(record, latestPublishedVersion, NOW);

        assertThat(view.connectivityStatus()).isEqualTo(expectedConnectivity);
        assertThat(view.syncStatus()).isEqualTo(expectedSync);
        assertThat(view.outdated()).isEqualTo(expectedOutdated);
        assertThat(view.hostAddress()).isEqualTo("172.18.0.10");
        assertThat(record.id()).isEqualTo("elegibilidade-credito:credito-01");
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
            "  custom-id ", key, "pod-1", null, STARTED, NOW, "  "
        );
        assertThat(custom.id()).isEqualTo("custom-id");
        assertThat(custom.hostAddress()).isNull();
    }
}
