package com.plataformadecisao.runtime.evaluation.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.plataformadecisao.runtime.evaluation.RuntimeTestFixtures;
import com.plataformadecisao.runtime.evaluation.adapter.out.memory.InMemoryAtomicSnapshotStore;
import com.plataformadecisao.runtime.evaluation.domain.exception.SnapshotIntegrityException;
import com.plataformadecisao.runtime.evaluation.domain.model.ActiveRuleSnapshot;
import com.plataformadecisao.runtime.evaluation.domain.model.IncomingRuleSnapshot;
import com.plataformadecisao.runtime.evaluation.domain.model.RuntimeIdentity;
import com.plataformadecisao.runtime.evaluation.domain.model.SnapshotApplyOutcome;
import com.plataformadecisao.runtime.evaluation.domain.port.out.RuntimeMetricsPort;
import com.plataformadecisao.runtime.evaluation.domain.port.out.SnapshotActivatedHookPort;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class SnapshotLifecycleServiceTest {

    private InMemoryAtomicSnapshotStore snapshotStore;
    private List<ActiveRuleSnapshot> hookCalls;
    private List<String> metricUpdates;
    private SnapshotLifecycleService service;

    @BeforeEach
    void setUp() {
        RuntimeIdentity identity = RuntimeTestFixtures.creditIdentity();
        this.snapshotStore = new InMemoryAtomicSnapshotStore();
        this.hookCalls = new ArrayList<>();
        this.metricUpdates = new ArrayList<>();
        SnapshotActivatedHookPort hookPort = hookCalls::add;
        RuntimeMetricsPort metricsPort = new RuntimeMetricsPort() {
            @Override
            public void recordEvaluation(String engineKey, boolean matched, boolean fallbackApplied, long durationMicros) {
            }

            @Override
            public void onActiveVersionChanged(String engineKey, String instanceId, int versionNumber) {
                metricUpdates.add(engineKey + ":" + instanceId + ":v" + versionNumber);
            }
        };
        Clock clock = Clock.fixed(RuntimeTestFixtures.FIXED_LOADED_AT, ZoneOffset.UTC);
        this.service = new SnapshotLifecycleService(identity, snapshotStore, hookPort, metricsPort, clock);
    }

    @Test
    void shouldIgnoreSnapshotFromDifferentEngineKey() {
        IncomingRuleSnapshot otherEngine = RuntimeTestFixtures.incomingCreditSnapshot(
            "evt-other", "alerta-fraude", 1, 700, new BigDecimal("5000")
        );

        SnapshotApplyOutcome outcome = service.apply(otherEngine);

        assertThat(outcome).isEqualTo(SnapshotApplyOutcome.IGNORED_OTHER_ENGINE);
        assertThat(snapshotStore.current()).isEmpty();
        assertThat(hookCalls).isEmpty();
        assertThat(metricUpdates).isEmpty();
    }

    @Test
    void shouldApplyValidSnapshotAndNotifyMetricsAndHook() {
        IncomingRuleSnapshot v1 = RuntimeTestFixtures.incomingCreditSnapshot(
            "evt-v1", "elegibilidade-credito", 1, 700, new BigDecimal("15000.00")
        );

        SnapshotApplyOutcome outcome = service.apply(v1);

        assertThat(outcome).isEqualTo(SnapshotApplyOutcome.APPLIED);
        assertThat(snapshotStore.current()).isPresent();
        ActiveRuleSnapshot active = snapshotStore.current().get();
        assertThat(active.versionNumber()).isEqualTo(1);
        assertThat(active.loadedAt()).isEqualTo(RuntimeTestFixtures.FIXED_LOADED_AT);
        assertThat(hookCalls).containsExactly(active);
        assertThat(metricUpdates).containsExactly("elegibilidade-credito:credito-1:v1");
    }

    @Test
    void shouldVerifyChecksumCaseInsensitivelyWhenApplyingBootstrapSnapshotWithoutEventId() {
        IncomingRuleSnapshot base = RuntimeTestFixtures.incomingCreditSnapshot(
            null, "elegibilidade-credito", 1, 700, new BigDecimal("15000")
        );
        IncomingRuleSnapshot uppercaseChecksum = new IncomingRuleSnapshot(
            null,
            base.engineKey(),
            base.versionNumber(),
            base.contract(),
            base.ruleDefinition(),
            base.checksumSha256().toUpperCase(),
            base.publishedAt()
        );

        assertThat(service.apply(uppercaseChecksum)).isEqualTo(SnapshotApplyOutcome.APPLIED);
    }

    @Test
    void shouldIgnoreDuplicateEventIdIdempotently() {
        IncomingRuleSnapshot v2 = RuntimeTestFixtures.incomingCreditSnapshot(
            "evt-dup-2", "elegibilidade-credito", 2, 710, new BigDecimal("20000")
        );

        assertThat(service.apply(v2)).isEqualTo(SnapshotApplyOutcome.APPLIED);
        assertThat(service.apply(v2)).isEqualTo(SnapshotApplyOutcome.IGNORED_DUPLICATE_EVENT);
        assertThat(hookCalls).hasSize(1);
        assertThat(metricUpdates).hasSize(1);
    }

    @Test
    void shouldIgnoreStaleOrEqualVersionWithDistinctEventId() {
        service.apply(RuntimeTestFixtures.incomingCreditSnapshot(
            "evt-v3", "elegibilidade-credito", 3, 720, new BigDecimal("25000")
        ));

        SnapshotApplyOutcome staleOutcome = service.apply(RuntimeTestFixtures.incomingCreditSnapshot(
            "evt-v2", "elegibilidade-credito", 2, 700, new BigDecimal("10000")
        ));

        assertThat(staleOutcome).isEqualTo(SnapshotApplyOutcome.IGNORED_STALE_VERSION);
        assertThat(snapshotStore.current()).get().extracting("versionNumber").isEqualTo(3);
        assertThat(hookCalls).hasSize(1);
        assertThat(metricUpdates).hasSize(1);
    }

    @Test
    void shouldThrowIntegrityExceptionWithoutReplacingActiveSnapshotWhenChecksumFails() {
        service.apply(RuntimeTestFixtures.incomingCreditSnapshot(
            "evt-v1", "elegibilidade-credito", 1, 700, new BigDecimal("15000")
        ));
        IncomingRuleSnapshot valid = RuntimeTestFixtures.incomingCreditSnapshot(
            "evt-corrupted", "elegibilidade-credito", 2, 700, new BigDecimal("999999")
        );
        IncomingRuleSnapshot tampered = new IncomingRuleSnapshot(
            valid.eventId(),
            valid.engineKey(),
            valid.versionNumber(),
            valid.contract(),
            valid.ruleDefinition(),
            "0000000000000000000000000000000000000000000000000000000000000000",
            valid.publishedAt()
        );

        assertThatThrownBy(() -> service.apply(tampered))
            .isInstanceOf(SnapshotIntegrityException.class);
        assertThat(snapshotStore.current()).get().extracting("versionNumber").isEqualTo(1);
        assertThat(hookCalls).hasSize(1);
        assertThat(metricUpdates).hasSize(1);
    }
}
