package com.plataformadecisao.runtime.heartbeat.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.plataformadecisao.core.engine.EngineKey;
import com.plataformadecisao.runtime.evaluation.RuntimeTestFixtures;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class RuntimeHeartbeatTest {

    private static final Instant NOW = Instant.parse("2026-11-21T15:00:00Z");

    @Test
    void shouldCreateHeartbeatWithOptionalFieldsNormalizedAndComputePartitionKey() {
        RuntimeHeartbeat withoutSnapshot = new RuntimeHeartbeat(
            new EngineKey("elegibilidade-credito"),
            "  credito-1 ",
            null,
            RuntimeTestFixtures.FIXED_STARTED_AT,
            NOW,
            "   "
        );
        assertThat(withoutSnapshot.instanceId()).isEqualTo("credito-1");
        assertThat(withoutSnapshot.activeVersion()).isNull();
        assertThat(withoutSnapshot.hostAddress()).isNull();
        assertThat(withoutSnapshot.partitionKey()).isEqualTo("elegibilidade-credito:credito-1");

        RuntimeHeartbeat withSnapshot = new RuntimeHeartbeat(
            new EngineKey("elegibilidade-credito"),
            "credito-2",
            3,
            RuntimeTestFixtures.FIXED_STARTED_AT,
            NOW,
            " 172.18.0.10 "
        );
        assertThat(withSnapshot.activeVersion()).isEqualTo(3);
        assertThat(withSnapshot.hostAddress()).isEqualTo("172.18.0.10");
        assertThat(withSnapshot.partitionKey()).isEqualTo("elegibilidade-credito:credito-2");
    }

    @Test
    void shouldRejectInvalidHeartbeatInvariants() {
        EngineKey key = new EngineKey("elegibilidade-credito");
        assertThatThrownBy(() -> new RuntimeHeartbeat(null, "pod-1", 1, RuntimeTestFixtures.FIXED_STARTED_AT, NOW, null))
            .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new RuntimeHeartbeat(key, "  ", 1, RuntimeTestFixtures.FIXED_STARTED_AT, NOW, null))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new RuntimeHeartbeat(
            key,
            "x".repeat(RuntimeHeartbeat.MAX_INSTANCE_ID_LENGTH + 1),
            1,
            RuntimeTestFixtures.FIXED_STARTED_AT,
            NOW,
            null
        )).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new RuntimeHeartbeat(key, "pod-1", 0, RuntimeTestFixtures.FIXED_STARTED_AT, NOW, null))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new RuntimeHeartbeat(key, "pod-1", 1, null, NOW, null))
            .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new RuntimeHeartbeat(key, "pod-1", 1, RuntimeTestFixtures.FIXED_STARTED_AT, null, null))
            .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new RuntimeHeartbeat(key, "pod-1", 1, RuntimeTestFixtures.FIXED_STARTED_AT, NOW, null, -1L, "RUNNING", null, null))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new RuntimeHeartbeat(key, "pod-1", 1, RuntimeTestFixtures.FIXED_STARTED_AT, NOW, null, 0L, "INVALIDO", null, null))
            .isInstanceOf(IllegalArgumentException.class);
    }
}
