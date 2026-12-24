package com.plataformadecisao.runtime.evaluation.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.plataformadecisao.core.evaluation.DecisionTableEvaluator;
import com.plataformadecisao.core.evaluation.EvaluationResult;
import com.plataformadecisao.core.evaluation.RuleEvaluator;
import com.plataformadecisao.runtime.evaluation.RuntimeTestFixtures;
import com.plataformadecisao.runtime.evaluation.adapter.out.memory.InMemoryAtomicSnapshotStore;
import com.plataformadecisao.runtime.evaluation.domain.exception.EngineSnapshotNotLoadedException;
import com.plataformadecisao.runtime.evaluation.domain.model.ActiveRuleSnapshot;
import com.plataformadecisao.runtime.evaluation.domain.model.RuntimeEvaluationOutcome;
import com.plataformadecisao.runtime.evaluation.domain.model.RuntimeState;
import com.plataformadecisao.runtime.evaluation.domain.port.out.RuntimeMetricsPort;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class RuntimeEvaluationServiceTest {

    private InMemoryAtomicSnapshotStore snapshotStore;
    private RecordingMetricsPort metricsPort;
    private RuntimeEvaluationService service;

    @BeforeEach
    void setUp() {
        this.snapshotStore = new InMemoryAtomicSnapshotStore();
        this.metricsPort = new RecordingMetricsPort();
        this.service = new RuntimeEvaluationService(
            RuntimeTestFixtures.creditIdentity(),
            snapshotStore,
            new DecisionTableEvaluator(),
            metricsPort
        );
    }

    @Test
    void shouldThrowEngineNotReadyWhenNoSnapshotIsLoaded() {
        assertThatThrownBy(() -> service.evaluate(Map.of("score", 750, "rendaMensal", new BigDecimal("4000"))))
            .isInstanceOf(EngineSnapshotNotLoadedException.class)
            .satisfies(ex -> assertThat(((EngineSnapshotNotLoadedException) ex).getCode()).isEqualTo("ENGINE_NOT_READY"));

        RuntimeState state = service.getState();
        assertThat(state.engineKey().value()).isEqualTo("elegibilidade-credito");
        assertThat(state.instanceId()).isEqualTo("credito-1");
        assertThat(state.snapshotLoaded()).isFalse();
        assertThat(state.activeVersion()).isNull();
        assertThat(state.checksumSha256()).isNull();
        assertThat(state.loadedAt()).isNull();
        assertThat(state.startedAt()).isEqualTo(RuntimeTestFixtures.FIXED_STARTED_AT);
    }

    @Test
    void shouldEvaluateMatchingRuleWithBigDecimalPrecisionAndRecordMetrics() {
        ActiveRuleSnapshot snapshot = RuntimeTestFixtures.activeCreditSnapshot(3);
        snapshotStore.tryApplyMonotonic(snapshot, "evt-v3");

        RuntimeEvaluationOutcome outcome = service.evaluate(
            Map.of("score", 750, "rendaMensal", new BigDecimal("3000.50"))
        );

        assertThat(outcome.engineKey().value()).isEqualTo("elegibilidade-credito");
        assertThat(outcome.ruleVersion()).isEqualTo(3);
        assertThat(outcome.matched()).isTrue();
        assertThat(outcome.fallbackApplied()).isFalse();
        assertThat(outcome.appliedRuleId()).isEqualTo("regra-vip");
        assertThat(outcome.output()).containsEntry("aprovado", true);
        assertThat((BigDecimal) outcome.output().get("limiteAprovado")).isEqualByComparingTo("15000.00");
        assertThat(outcome.evaluationTimeMs()).isGreaterThanOrEqualTo(0.0);
        assertThat(outcome.instanceId()).isEqualTo("credito-1");
        assertThat(metricsPort.events).hasSize(1);
        assertThat(metricsPort.events.getFirst().matched()).isTrue();
        assertThat(metricsPort.events.getFirst().fallbackApplied()).isFalse();

        RuntimeState state = service.getState();
        assertThat(state.snapshotLoaded()).isTrue();
        assertThat(state.activeVersion()).isEqualTo(3);
        assertThat(state.checksumSha256()).isEqualTo(snapshot.checksumSha256());
        assertThat(state.loadedAt()).isEqualTo(RuntimeTestFixtures.FIXED_LOADED_AT);
    }

    @Test
    void shouldReturnDefaultOutputWhenNoConditionalRuleAndNoFallbackMatches() {
        snapshotStore.tryApplyMonotonic(RuntimeTestFixtures.activeCreditSnapshot(2), "evt-v2");

        RuntimeEvaluationOutcome outcome = service.evaluate(
            Map.of("score", 500, "rendaMensal", new BigDecimal("1500.00"))
        );

        assertThat(outcome.matched()).isFalse();
        assertThat(outcome.fallbackApplied()).isFalse();
        assertThat(outcome.appliedRuleId()).isNull();
        assertThat(outcome.output()).containsEntry("aprovado", false);
        assertThat(metricsPort.events).hasSize(1);
        assertThat(metricsPort.events.getFirst().matched()).isFalse();
        assertThat(metricsPort.events.getFirst().fallbackApplied()).isFalse();
    }

    @Test
    void shouldApplyFallbackRuleWhenNoConditionalRuleMatches() {
        var contract = RuntimeTestFixtures.creditContract();
        var conditional = RuntimeTestFixtures.creditDecisionTable(700, new BigDecimal("15000.00"));
        var tableWithFallback = new com.plataformadecisao.core.rule.DecisionTableDefinition(
            com.plataformadecisao.core.rule.HitPolicy.PRIORITY,
            List.of(
                conditional.rules().getFirst(),
                new com.plataformadecisao.core.rule.DecisionRule(
                    "fallback-negacao",
                    2,
                    1,
                    "Fallback padrão",
                    true,
                    List.of(),
                    Map.of("aprovado", false, "limiteAprovado", BigDecimal.ZERO)
                )
            ),
            null
        );
        String checksum = com.plataformadecisao.core.publication.RuleSnapshotChecksum.computeSha256(
            contract, tableWithFallback
        );
        snapshotStore.tryApplyMonotonic(new ActiveRuleSnapshot(
            RuntimeTestFixtures.creditIdentity().configuredEngineKey(),
            2,
            contract,
            tableWithFallback,
            checksum,
            RuntimeTestFixtures.FIXED_PUBLISHED_AT,
            RuntimeTestFixtures.FIXED_LOADED_AT
        ), "evt-fb-v2");

        RuntimeEvaluationOutcome outcome = service.evaluate(
            Map.of("score", 500, "rendaMensal", new BigDecimal("1500.00"))
        );

        assertThat(outcome.matched()).isTrue();
        assertThat(outcome.fallbackApplied()).isTrue();
        assertThat(outcome.appliedRuleId()).isEqualTo("fallback-negacao");
        assertThat(outcome.output()).containsEntry("aprovado", false);
        assertThat(metricsPort.events).hasSize(1);
        assertThat(metricsPort.events.getFirst().matched()).isTrue();
        assertThat(metricsPort.events.getFirst().fallbackApplied()).isTrue();
    }

    @Test
    void shouldConvertMicrosToRoundedMillisecondsDeterministically() {
        snapshotStore.tryApplyMonotonic(RuntimeTestFixtures.activeCreditSnapshot(4), "evt-v4");
        RuleEvaluator stubEvaluator = (ruleDef, contract, input) -> new EvaluationResult(
            true,
            false,
            "regra-vip",
            "Stub",
            Map.of("aprovado", true),
            List.of(),
            1236L
        );
        RuntimeEvaluationService stubService = new RuntimeEvaluationService(
            RuntimeTestFixtures.creditIdentity(),
            snapshotStore,
            stubEvaluator,
            metricsPort
        );

        RuntimeEvaluationOutcome outcome = stubService.evaluate(Map.of("score", 700));

        assertThat(outcome.evaluationTimeMs()).isEqualTo(1.236);
        assertThat(metricsPort.events).singleElement().satisfies(ev -> {
            assertThat(ev.engineKey()).isEqualTo("elegibilidade-credito");
            assertThat(ev.durationMicros()).isEqualTo(1236L);
        });
    }

    @Test
    void shouldTrackExecutionsLastMinuteAndExposeNodeMetadata() {
        snapshotStore.tryApplyMonotonic(RuntimeTestFixtures.activeCreditSnapshot(3), "evt-v3");
        var tracker = new com.plataformadecisao.runtime.evaluation.adapter.out.memory.InMemoryExecutionRateTrackerAdapter(
            java.time.Clock.fixed(RuntimeTestFixtures.FIXED_LOADED_AT, java.time.ZoneOffset.UTC)
        );
        RuntimeEvaluationService trackedService = new RuntimeEvaluationService(
            RuntimeTestFixtures.creditIdentity(),
            snapshotStore,
            new DecisionTableEvaluator(),
            metricsPort,
            tracker,
            " k8s-node-1 ",
            " prod-ns "
        );

        trackedService.evaluate(Map.of("score", 750, "rendaMensal", new BigDecimal("3000.50")));
        trackedService.evaluate(Map.of("score", 500, "rendaMensal", new BigDecimal("1500.00")));

        RuntimeState state = trackedService.getState();
        assertThat(state.executionsLastMinute()).isEqualTo(2L);
        assertThat(state.nodeName()).isEqualTo("k8s-node-1");
        assertThat(state.podNamespace()).isEqualTo("prod-ns");
    }

    private record MetricRecord(String engineKey, boolean matched, boolean fallbackApplied, long durationMicros) {
    }

    private static final class RecordingMetricsPort implements RuntimeMetricsPort {
        private final List<MetricRecord> events = new ArrayList<>();

        @Override
        public void recordEvaluation(String engineKey, boolean matched, boolean fallbackApplied, long durationMicros) {
            events.add(new MetricRecord(engineKey, matched, fallbackApplied, durationMicros));
        }

        @Override
        public void onActiveVersionChanged(String engineKey, String instanceId, int versionNumber) {
        }
    }
}
