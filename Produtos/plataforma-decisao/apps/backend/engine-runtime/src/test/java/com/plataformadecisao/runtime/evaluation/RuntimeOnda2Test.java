package com.plataformadecisao.runtime.evaluation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.plataformadecisao.core.audit.AuditPolicy;
import com.plataformadecisao.core.audit.DecisionAuditRecord;
import com.plataformadecisao.core.audit.MaskingStrategy;
import com.plataformadecisao.core.engine.EngineContract;
import com.plataformadecisao.core.engine.EngineKey;
import com.plataformadecisao.core.engine.FieldType;
import com.plataformadecisao.core.engine.InputFieldDefinition;
import com.plataformadecisao.core.engine.OutputFieldDefinition;
import com.plataformadecisao.core.evaluation.DecisionTableEvaluator;
import com.plataformadecisao.core.experiment.ExperimentMode;
import com.plataformadecisao.core.experiment.ExperimentPolicy;
import com.plataformadecisao.core.experiment.ExperimentStatus;
import com.plataformadecisao.core.rule.ConditionOperator;
import com.plataformadecisao.core.rule.DecisionRule;
import com.plataformadecisao.core.rule.DecisionTableDefinition;
import com.plataformadecisao.core.rule.HitPolicy;
import com.plataformadecisao.core.rule.RuleCondition;
import com.plataformadecisao.runtime.evaluation.adapter.out.memory.InMemoryAtomicSnapshotStore;
import com.plataformadecisao.runtime.evaluation.adapter.out.memory.InMemoryExperimentSlotStore;
import com.plataformadecisao.runtime.evaluation.application.service.RuntimeEvaluationService;
import com.plataformadecisao.runtime.evaluation.domain.model.ActiveExperimentSlot;
import com.plataformadecisao.runtime.evaluation.domain.model.ActiveRuleSnapshot;
import com.plataformadecisao.runtime.evaluation.domain.model.IncomingRuleSnapshot;
import com.plataformadecisao.runtime.evaluation.domain.model.RuntimeEvaluationOutcome;
import com.plataformadecisao.runtime.evaluation.domain.model.RuntimeIdentity;
import com.plataformadecisao.runtime.evaluation.domain.model.RuntimeState;
import com.plataformadecisao.runtime.evaluation.domain.port.in.EvaluateDecisionUseCase;
import com.plataformadecisao.runtime.evaluation.domain.port.out.AuditEventDispatcherPort;
import com.plataformadecisao.runtime.evaluation.domain.port.out.ExecutionRateTrackerPort;
import com.plataformadecisao.runtime.evaluation.domain.port.out.ExperimentSlotStorePort;
import com.plataformadecisao.runtime.evaluation.domain.port.out.RuntimeMetricsPort;
import com.plataformadecisao.runtime.evaluation.domain.port.out.ShadowEvaluationDispatcherPort;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class RuntimeOnda2Test {

    private static final Instant NOW = Instant.parse("2026-12-25T12:00:00Z");
    private static final EngineKey KEY = new EngineKey("credito");
    private static final EngineContract CONTRACT = new EngineContract(
        List.of(
            new InputFieldDefinition("score", FieldType.NUMBER, true, "Score"),
            new InputFieldDefinition("cpf", FieldType.STRING, false, "CPF", true)
        ),
        List.of(new OutputFieldDefinition("decisao", FieldType.STRING, "Decisão"))
    );

    private static DecisionTableDefinition table(String decisao) {
        return new DecisionTableDefinition(
            HitPolicy.FIRST,
            List.of(new DecisionRule("r1", 1, 1, "regra", true,
                List.of(new RuleCondition("score", ConditionOperator.GREATER_OR_EQUAL, BigDecimal.valueOf(600))),
                Map.of("decisao", decisao))),
            Map.of("decisao", "NEGADO")
        );
    }

    private static ActiveRuleSnapshot snapshot(int version, String decisao, AuditPolicy ap) {
        return new ActiveRuleSnapshot(KEY, version, CONTRACT, table(decisao), "sha-" + version, NOW, NOW, ap);
    }

    @Test
    void deveExecutarShadowRetornandoChampionEMascararPiiAntesDeEmitirAuditoria() {
        InMemoryAtomicSnapshotStore store = new InMemoryAtomicSnapshotStore();
        InMemoryExperimentSlotStore slotStore = new InMemoryExperimentSlotStore();
        AuditPolicy ap = new AuditPolicy(true, 1.0, 90, MaskingStrategy.REDACT, List.of("cpf"));
        ActiveRuleSnapshot v1 = snapshot(1, "CHAMP_OK", ap);
        ActiveRuleSnapshot v2 = snapshot(2, "CHALL_OK", ap);
        store.tryApplyMonotonic(v1, "e1");
        ExperimentPolicy shadowPolicy = new ExperimentPolicy("exp-1", "NATIVE", "credito", ExperimentMode.SHADOW, 1, 2, 0, null, 1L, ExperimentStatus.ACTIVE);
        slotStore.tryApplySlot(new ActiveExperimentSlot(shadowPolicy, v1, v2), "exp-e1");

        ShadowEvaluationDispatcherPort shadowDispatcher = mock(ShadowEvaluationDispatcherPort.class);
        AuditEventDispatcherPort auditDispatcher = mock(AuditEventDispatcherPort.class);
        RuntimeEvaluationService service = new RuntimeEvaluationService(
            RuntimeIdentity.create("credito", "pod-1", NOW), store, new DecisionTableEvaluator(),
            RuntimeMetricsPort.NOOP, ExecutionRateTrackerPort.NOOP, "  node-a  ", "  ns-a  "
        );
        service.configureOnda2(slotStore, shadowDispatcher, auditDispatcher, "salt-test", true);

        RuntimeEvaluationOutcome out = service.evaluate(Map.of("score", 750, "cpf", "12345678900"), "k1", "corr-1");
        assertThat(out.ruleVersion()).isEqualTo(1);
        assertThat(out.variant()).isEqualTo("CHAMPION");
        assertThat(out.decisionId()).isNotBlank();
        assertThat(out.output()).containsEntry("decisao", "CHAMP_OK");
        verify(shadowDispatcher).dispatch(any(), any(), any(), any(), any(), any(), any(Boolean.class), any(), any(Double.class));

        ArgumentCaptor<DecisionAuditRecord> captor = ArgumentCaptor.forClass(DecisionAuditRecord.class);
        verify(auditDispatcher).enqueue(captor.capture());
        assertThat(captor.getValue().inputMasked()).containsEntry("cpf", "***");
        assertThat(captor.getValue().trace()).hasSize(1);
        Map<String, Object> ruleTrace = captor.getValue().trace().getFirst();
        assertThat(ruleTrace).containsEntry("ruleId", "r1")
            .containsEntry("order", 1)
            .containsEntry("priority", 1)
            .containsKey("status")
            .containsKey("conditions");

        RuntimeState state = service.getState();
        assertThat(state.nodeName()).isEqualTo("node-a");
        assertThat(state.podNamespace()).isEqualTo("ns-a");
    }

    @Test
    void deveExecutarSplitDeterministicoSemAcionarShadowDispatcherECobrirTraceDesabilitado() {
        InMemoryAtomicSnapshotStore store = new InMemoryAtomicSnapshotStore();
        InMemoryExperimentSlotStore slotStore = new InMemoryExperimentSlotStore();
        ActiveRuleSnapshot v1 = snapshot(1, "V1", AuditPolicy.DEFAULT);
        ActiveRuleSnapshot v2 = snapshot(2, "V2", AuditPolicy.DEFAULT);
        ExperimentPolicy split = new ExperimentPolicy("exp-2", "NATIVE", "credito", ExperimentMode.SPLIT, 1, 2, 50, "clienteId", 1L, ExperimentStatus.ACTIVE);
        slotStore.tryApplySlot(new ActiveExperimentSlot(split, v1, v2), "ev-2");

        ShadowEvaluationDispatcherPort shadowDispatcher = mock(ShadowEvaluationDispatcherPort.class);
        AuditEventDispatcherPort auditDispatcher = mock(AuditEventDispatcherPort.class);
        RuntimeEvaluationService service = new RuntimeEvaluationService(
            RuntimeIdentity.create("credito", "pod-1", NOW), store, new DecisionTableEvaluator(),
            RuntimeMetricsPort.NOOP, ExecutionRateTrackerPort.NOOP, "   ", "   "
        );
        service.configureOnda2(slotStore, shadowDispatcher, auditDispatcher, "salt", false);

        RuntimeEvaluationOutcome a = service.evaluate(Map.of("score", 700, "clienteId", "cli-123"), null, "c1");
        RuntimeEvaluationOutcome b = service.evaluate(Map.of("score", 700, "clienteId", "cli-123"), null, "c2");
        assertThat(a.variant()).isEqualTo(b.variant());
        assertThat(a.ruleVersion()).isEqualTo(b.ruleVersion());
        verify(shadowDispatcher, never()).dispatch(any(), any(), any(), any(), any(), any(), any(Boolean.class), any(), any(Double.class));

        ArgumentCaptor<DecisionAuditRecord> captor = ArgumentCaptor.forClass(DecisionAuditRecord.class);
        verify(auditDispatcher, org.mockito.Mockito.times(2)).enqueue(captor.capture());
        assertThat(captor.getValue().trace()).isEmpty();
        assertThat(service.getState().nodeName()).isNull();
        assertThat(service.getState().podNamespace()).isNull();
    }

    @Test
    void deveIgnorarAuditoriaQuandoDesabilitadaOuSampleZeroEUsarFallbacksNoop() {
        InMemoryAtomicSnapshotStore store = new InMemoryAtomicSnapshotStore();
        AuditEventDispatcherPort auditDispatcher = mock(AuditEventDispatcherPort.class);
        AuditPolicy disabled = new AuditPolicy(false, 1.0, 90, MaskingStrategy.REDACT, List.of());
        store.tryApplyMonotonic(snapshot(1, "OK", disabled), "e-dis");

        InMemoryExperimentSlotStore slotStore = new InMemoryExperimentSlotStore();
        ExperimentPolicy stopped = new ExperimentPolicy("exp-s", "NATIVE", "credito", ExperimentMode.SHADOW, 1, 2, 0, null, 1L, ExperimentStatus.STOPPED);
        slotStore.tryApplySlot(new ActiveExperimentSlot(stopped, snapshot(1, "V1", disabled), snapshot(2, "V2", disabled)), "e-stop");

        RuntimeEvaluationService service = new RuntimeEvaluationService(
            RuntimeIdentity.create("credito", "pod-1", NOW), store, new DecisionTableEvaluator(),
            RuntimeMetricsPort.NOOP, ExecutionRateTrackerPort.NOOP, null, null
        );
        service.configureOnda2(slotStore, null, auditDispatcher, null, true);

        RuntimeEvaluationOutcome out = service.evaluate(Map.of("score", 700), null, null);
        assertThat(out.output()).containsEntry("decisao", "OK");
        verify(auditDispatcher, never()).enqueue(any());

        // sampleRate == 0.0 também não emite auditoria
        store.tryApplyMonotonic(snapshot(2, "OK2", new AuditPolicy(true, 0.0, 90, MaskingStrategy.REDACT, List.of())), "e-zero");
        service.evaluate(Map.of("score", 700), null, null);
        verify(auditDispatcher, never()).enqueue(any());

        // configureOnda2 com tudo null usa NOOPs sem falhar
        service.configureOnda2(null, null, null, null, false);
        assertThat(service.evaluate(Map.of("score", 700), null, null).ruleVersion()).isEqualTo(2);

        // sampleRate parcial (< 1.0) executa sem erro
        store.tryApplyMonotonic(snapshot(3, "OK3", new AuditPolicy(true, 0.5, 90, MaskingStrategy.REDACT, List.of())), "e-half");
        service.configureOnda2(null, null, auditDispatcher, "s", false);
        for (int i = 0; i < 40; i++) {
            service.evaluate(Map.of("score", 700), null, "c-" + i);
        }
        verify(auditDispatcher, org.mockito.Mockito.atLeastOnce()).enqueue(any());
        verify(auditDispatcher, org.mockito.Mockito.atMost(39)).enqueue(any());
    }

    @Test
    void deveCobrirDefaultsENoopPortsDeDominio() {
        ActiveRuleSnapshot active = new ActiveRuleSnapshot(KEY, 1, CONTRACT, table("OK"), "  sha  ", NOW, NOW, null);
        assertThat(active.auditPolicy()).isEqualTo(AuditPolicy.DEFAULT);
        assertThat(active.checksumSha256()).isEqualTo("sha");

        IncomingRuleSnapshot incoming = new IncomingRuleSnapshot("  ", KEY, 1, CONTRACT, table("OK"), "  sha  ", NOW, null);
        assertThat(incoming.eventId()).isNull();
        assertThat(incoming.auditPolicy()).isEqualTo(AuditPolicy.DEFAULT);
        assertThat(incoming.checksumSha256()).isEqualTo("sha");
        assertThat(incoming.toActiveSnapshot(NOW).auditPolicy()).isEqualTo(AuditPolicy.DEFAULT);

        RuntimeEvaluationOutcome outcome = new RuntimeEvaluationOutcome(KEY, 1, true, false, "r1", null, 0.5, "pod-1", "d1", "   ");
        assertThat(outcome.output()).isEmpty();
        assertThat(outcome.variant()).isEqualTo("CHAMPION");

        assertThat(ExperimentSlotStorePort.NOOP.activeSlot()).isEmpty();
        assertThat(ExperimentSlotStorePort.NOOP.findCachedVersion(1)).isEmpty();
        assertThat(ExperimentSlotStorePort.NOOP.containsExperimentEventId("e")).isFalse();
        assertThat(ExperimentSlotStorePort.NOOP.tryApplySlot(null, "e")).isFalse();
        assertThat(ExperimentSlotStorePort.NOOP.clearSlotIfNewer(1L, "e")).isFalse();

        EvaluateDecisionUseCase legacy = new EvaluateDecisionUseCase() {
            @Override public RuntimeEvaluationOutcome evaluate(Map<String, Object> input) { return outcome; }
        };
        assertThat(legacy.evaluate(Map.of(), "rk", "cid")).isSameAs(outcome);
        assertThatThrownBy(() -> new RuntimeEvaluationOutcome(KEY, 1, true, false, "r1", Map.of(), 0.5, " ", "d1", "CHAMPION"))
            .isInstanceOf(IllegalArgumentException.class);
        assertThat(new RuntimeEvaluationOutcome(KEY, 1, true, false, "r1", Map.of("k", "v"), 0.5, "pod-1", "d1", null).variant())
            .isEqualTo("CHAMPION");
        assertThat(new RuntimeEvaluationOutcome(KEY, 1, true, false, "r1", Map.of(), 0.5, "pod-1", "d1", "CHALLENGER").output())
            .isEmpty();

        // RuntimeState: executionsLastMinute negativo -> 0, 0 -> 0, positivo preservado, nodeName/podNamespace null vs blank vs texto
        RuntimeState sNeg = new RuntimeState(KEY, "pod-1", false, null, null, null, NOW, -5L, " ", " ");
        assertThat(sNeg.executionsLastMinute()).isZero();
        assertThat(sNeg.nodeName()).isNull();
        assertThat(sNeg.podNamespace()).isNull();
        RuntimeState sZero = new RuntimeState(KEY, "pod-1", false, null, null, null, NOW, 0L, null, null);
        assertThat(sZero.executionsLastMinute()).isZero();
        assertThat(sZero.nodeName()).isNull();
        assertThat(sZero.podNamespace()).isNull();
        RuntimeState sPos = new RuntimeState(KEY, "pod-1", true, 1, "sha", NOW, NOW, 7L, " n1 ", " ns1 ");
        assertThat(sPos.executionsLastMinute()).isEqualTo(7L);
        assertThat(sPos.nodeName()).isEqualTo("n1");
        assertThat(sPos.podNamespace()).isEqualTo("ns1");

        // RuntimeHeartbeat: limite MAX_INSTANCE_ID_LENGTH, lifecycleState blank -> RUNNING, nodeName/podNamespace
        String exact120 = "a".repeat(120);
        var hb120 = new com.plataformadecisao.runtime.heartbeat.domain.model.RuntimeHeartbeat(
            KEY, exact120, 1, NOW, NOW, null, 0L, " ", " n1 ", " ns1 "
        );
        assertThat(hb120.instanceId()).hasSize(120);
        assertThat(hb120.lifecycleState()).isEqualTo("RUNNING");
        assertThat(hb120.nodeName()).isEqualTo("n1");
        assertThat(hb120.podNamespace()).isEqualTo("ns1");
        var hbNull = new com.plataformadecisao.runtime.heartbeat.domain.model.RuntimeHeartbeat(
            KEY, "pod-1", 1, NOW, NOW, "  ", 0L, null, "  ", "  "
        );
        assertThat(hbNull.hostAddress()).isNull();
        assertThat(hbNull.nodeName()).isNull();
        assertThat(hbNull.podNamespace()).isNull();

        // EmitHeartbeatUseCase default emitShutdown
        var legacyHb = new com.plataformadecisao.runtime.heartbeat.domain.port.in.EmitHeartbeatUseCase() {
            @Override public boolean emit() { return true; }
        };
        assertThat(legacyHb.emitShutdown()).isFalse();

        // SPLIT 50% sobre múltiplas chaves deve exercitar CHAMPION (V1) e CHALLENGER (V2)
        InMemoryAtomicSnapshotStore store = new InMemoryAtomicSnapshotStore();
        InMemoryExperimentSlotStore slotStore = new InMemoryExperimentSlotStore();
        ActiveRuleSnapshot v1 = snapshot(1, "V1", AuditPolicy.DEFAULT);
        ActiveRuleSnapshot v2 = snapshot(2, "V2", AuditPolicy.DEFAULT);
        RuntimeEvaluationService svc = new RuntimeEvaluationService(
            RuntimeIdentity.create("credito", "pod-1", NOW), store, new DecisionTableEvaluator(),
            RuntimeMetricsPort.NOOP, ExecutionRateTrackerPort.NOOP, null, null
        );
        svc.configureOnda2(slotStore, null, null, "s", false);

        slotStore.tryApplySlot(new ActiveExperimentSlot(
            new ExperimentPolicy("e50", "NATIVE", "credito", ExperimentMode.SPLIT, 1, 2, 50, "clienteId", 1L, ExperimentStatus.ACTIVE), v1, v2), "ev-50");
        boolean sawChampion = false;
        boolean sawChallenger = false;
        for (int i = 0; i < 50; i++) {
            String key = "cli-" + i;
            RuntimeEvaluationOutcome r = svc.evaluate(Map.of("score", 700, "clienteId", key), key, "cid-" + i);
            if ("CHAMPION".equals(r.variant())) {
                assertThat(r.ruleVersion()).isEqualTo(1);
                assertThat(r.output()).containsEntry("decisao", "V1");
                sawChampion = true;
            } else {
                assertThat(r.variant()).isEqualTo("CHALLENGER");
                assertThat(r.ruleVersion()).isEqualTo(2);
                assertThat(r.output()).containsEntry("decisao", "V2");
                sawChallenger = true;
            }
        }
        assertThat(sawChampion).isTrue();
        assertThat(sawChallenger).isTrue();
    }
}
