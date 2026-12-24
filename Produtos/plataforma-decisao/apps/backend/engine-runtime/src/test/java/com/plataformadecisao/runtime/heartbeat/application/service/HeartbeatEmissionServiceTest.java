package com.plataformadecisao.runtime.heartbeat.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.plataformadecisao.runtime.evaluation.RuntimeTestFixtures;
import com.plataformadecisao.runtime.evaluation.adapter.out.memory.InMemoryAtomicSnapshotStore;
import com.plataformadecisao.runtime.heartbeat.domain.model.RuntimeHeartbeat;
import com.plataformadecisao.runtime.heartbeat.domain.port.out.HeartbeatPublisherPort;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;

class HeartbeatEmissionServiceTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-11-21T15:02:00Z");

    @Test
    void shouldEmitHeartbeatBeforeAndAfterSnapshotActivation() {
        InMemoryAtomicSnapshotStore store = new InMemoryAtomicSnapshotStore();
        List<RuntimeHeartbeat> published = new ArrayList<>();
        HeartbeatEmissionService service = new HeartbeatEmissionService(
            RuntimeTestFixtures.creditIdentity(),
            store,
            published::add,
            Clock.fixed(FIXED_NOW, ZoneOffset.UTC),
            " 10.0.0.15 "
        );

        assertThat(service.emit()).isTrue();
        assertThat(published).hasSize(1);
        assertThat(published.getFirst().activeVersion()).isNull();
        assertThat(published.getFirst().hostAddress()).isEqualTo("10.0.0.15");
        assertThat(published.getFirst().timestamp()).isEqualTo(FIXED_NOW);

        // Segunda emissão com mesma versão mantém sucesso (ramo DEBUG)
        assertThat(service.emit()).isTrue();
        assertThat(published).hasSize(2);

        // Ativação de v3 atualiza activeVersion reportado
        store.tryApplyMonotonic(RuntimeTestFixtures.activeCreditSnapshot(3), "evt-v3");
        assertThat(service.emit()).isTrue();
        assertThat(published).hasSize(3);
        assertThat(published.get(2).activeVersion()).isEqualTo(3);
    }

    @Test
    void shouldSwallowTransientKafkaFailuresToPreserveRestAutonomy() {
        InMemoryAtomicSnapshotStore store = new InMemoryAtomicSnapshotStore();
        AtomicBoolean fail = new AtomicBoolean(true);
        List<RuntimeHeartbeat> published = new ArrayList<>();
        HeartbeatPublisherPort publisher = hb -> {
            if (fail.get()) {
                throw new IllegalStateException("Kafka indisponível");
            }
            published.add(hb);
        };
        HeartbeatEmissionService service = new HeartbeatEmissionService(
            RuntimeTestFixtures.creditIdentity(),
            store,
            publisher,
            Clock.fixed(FIXED_NOW, ZoneOffset.UTC),
            "   "
        );

        assertThat(service.emit()).isFalse();
        assertThat(published).isEmpty();

        fail.set(false);
        assertThat(service.emit()).isTrue();
        assertThat(published).singleElement().satisfies(hb -> {
            assertThat(hb.hostAddress()).isNull();
            assertThat(hb.engineKey().value()).isEqualTo("elegibilidade-credito");
        });
    }

    @Test
    void shouldEmitShutdownOnceWithNodeMetadataAndBlockSubsequentRunningHeartbeats() {
        InMemoryAtomicSnapshotStore store = new InMemoryAtomicSnapshotStore();
        List<RuntimeHeartbeat> published = new ArrayList<>();
        com.plataformadecisao.runtime.evaluation.domain.port.out.ExecutionRateTrackerPort tracker =
            new com.plataformadecisao.runtime.evaluation.domain.port.out.ExecutionRateTrackerPort() {
                @Override
                public void recordExecution() {
                }

                @Override
                public long countExecutionsLastMinute() {
                    return 42L;
                }
            };
        HeartbeatEmissionService service = new HeartbeatEmissionService(
            RuntimeTestFixtures.creditIdentity(),
            store,
            published::add,
            Clock.fixed(FIXED_NOW, ZoneOffset.UTC),
            "10.0.0.15",
            tracker,
            " k8s-node-a ",
            " prod "
        );

        assertThat(service.emitShutdown()).isTrue();
        assertThat(service.emitShutdown()).isFalse();
        assertThat(service.emit()).isFalse();

        assertThat(published).singleElement().satisfies(hb -> {
            assertThat(hb.lifecycleState()).isEqualTo(RuntimeHeartbeat.LIFECYCLE_SHUTDOWN);
            assertThat(hb.executionsLastMinute()).isEqualTo(42L);
            assertThat(hb.nodeName()).isEqualTo("k8s-node-a");
            assertThat(hb.podNamespace()).isEqualTo("prod");
        });
    }
}
