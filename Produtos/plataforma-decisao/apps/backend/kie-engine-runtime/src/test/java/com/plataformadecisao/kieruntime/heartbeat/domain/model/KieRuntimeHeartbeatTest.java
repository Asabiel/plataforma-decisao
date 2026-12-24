package com.plataformadecisao.kieruntime.heartbeat.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.plataformadecisao.core.engine.EngineKey;
import com.plataformadecisao.kieruntime.evaluation.KieRuntimeTestFixtures;
import org.junit.jupiter.api.Test;

class KieRuntimeHeartbeatTest {

    @Test
    void deveCriarHeartbeatComPartitionKeyEValidarInvariantes() {
        EngineKey key = new EngineKey("credito-scorecard-dmn");
        KieRuntimeHeartbeat hb = new KieRuntimeHeartbeat(
            null,
            key,
            "  kie-credito-1  ",
            2,
            KieRuntimeTestFixtures.NOW.minusSeconds(60),
            KieRuntimeTestFixtures.NOW,
            "  pd-kie-1  ",
            45.5
        );

        assertThat(hb.engineType()).isEqualTo("APACHE_KIE_DMN");
        assertThat(hb.instanceId()).isEqualTo("kie-credito-1");
        assertThat(hb.hostAddress()).isEqualTo("pd-kie-1");
        assertThat(hb.partitionKey()).isEqualTo("APACHE_KIE_DMN:credito-scorecard-dmn:kie-credito-1");

        KieRuntimeHeartbeat blankHost = new KieRuntimeHeartbeat(
            "APACHE_KIE_DMN", key, "kie-1", null, KieRuntimeTestFixtures.NOW, KieRuntimeTestFixtures.NOW, "  ", null
        );
        assertThat(blankHost.hostAddress()).isNull();

        assertThatThrownBy(() -> new KieRuntimeHeartbeat(
            "APACHE_KIE_DMN", key, " ", 1, KieRuntimeTestFixtures.NOW, KieRuntimeTestFixtures.NOW, null, null
        )).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new KieRuntimeHeartbeat(
            "APACHE_KIE_DMN", key, "a".repeat(121), 1, KieRuntimeTestFixtures.NOW, KieRuntimeTestFixtures.NOW, null, null
        )).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new KieRuntimeHeartbeat(
            "APACHE_KIE_DMN", key, "kie-1", 0, KieRuntimeTestFixtures.NOW, KieRuntimeTestFixtures.NOW, null, null
        )).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new KieRuntimeHeartbeat(
            "APACHE_KIE_DMN", key, "kie-1", 1, KieRuntimeTestFixtures.NOW, KieRuntimeTestFixtures.NOW, null, -1.0
        )).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new KieRuntimeHeartbeat(
            "APACHE_KIE_DMN", key, "kie-1", 1, KieRuntimeTestFixtures.NOW, KieRuntimeTestFixtures.NOW, null, 10.0,
            -1L, "RUNNING", null, null
        )).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new KieRuntimeHeartbeat(
            "APACHE_KIE_DMN", key, "kie-1", 1, KieRuntimeTestFixtures.NOW, KieRuntimeTestFixtures.NOW, null, 10.0,
            0L, "INVALIDO", null, null
        )).isInstanceOf(IllegalArgumentException.class);
    }
}
