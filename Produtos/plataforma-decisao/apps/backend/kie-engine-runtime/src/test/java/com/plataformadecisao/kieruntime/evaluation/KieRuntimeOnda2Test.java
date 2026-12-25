package com.plataformadecisao.kieruntime.evaluation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.plataformadecisao.core.audit.AuditPolicy;
import com.plataformadecisao.core.audit.DecisionAuditRecord;
import com.plataformadecisao.core.audit.MaskingStrategy;
import com.plataformadecisao.core.engine.EngineKey;
import com.plataformadecisao.core.experiment.ExperimentMode;
import com.plataformadecisao.core.experiment.ExperimentPolicy;
import com.plataformadecisao.core.experiment.ExperimentStatus;
import com.plataformadecisao.kieruntime.evaluation.adapter.out.memory.InMemoryAtomicKieSnapshotStore;
import com.plataformadecisao.kieruntime.evaluation.adapter.out.memory.InMemoryKieExperimentSlotStore;
import com.plataformadecisao.kieruntime.evaluation.application.service.KieRuntimeEvaluationService;
import com.plataformadecisao.kieruntime.evaluation.domain.model.ActiveKieExperimentSlot;
import com.plataformadecisao.kieruntime.evaluation.domain.model.CompiledKieSnapshot;
import com.plataformadecisao.kieruntime.evaluation.domain.model.CompiledKieSnapshotMetadata;
import com.plataformadecisao.kieruntime.evaluation.domain.model.KieDecisionOutcome;
import com.plataformadecisao.kieruntime.evaluation.domain.model.KieDmnSnapshotCandidate;
import com.plataformadecisao.kieruntime.evaluation.domain.model.KieEvaluationCommand;
import com.plataformadecisao.kieruntime.evaluation.domain.model.KieEvaluationOutcome;
import com.plataformadecisao.kieruntime.evaluation.domain.model.KieEvaluationResult;
import com.plataformadecisao.kieruntime.evaluation.domain.model.KieRuntimeIdentity;
import com.plataformadecisao.kieruntime.evaluation.domain.model.KieRuntimeState;
import com.plataformadecisao.kieruntime.evaluation.domain.port.out.CompiledKieDmnEvaluatorPort;
import com.plataformadecisao.kieruntime.evaluation.domain.port.out.KieAuditEventDispatcherPort;
import com.plataformadecisao.kieruntime.evaluation.domain.port.out.KieExecutionRateTrackerPort;
import com.plataformadecisao.kieruntime.evaluation.domain.port.out.KieExperimentSlotStorePort;
import com.plataformadecisao.kieruntime.evaluation.domain.port.out.KieRuntimeMetricsPort;
import com.plataformadecisao.kieruntime.evaluation.domain.port.out.KieShadowEvaluationDispatcherPort;
import com.plataformadecisao.kieruntime.heartbeat.domain.model.KieRuntimeHeartbeat;
import com.plataformadecisao.kieruntime.heartbeat.domain.port.in.EmitKieHeartbeatUseCase;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class KieRuntimeOnda2Test {

    private static final Instant NOW = Instant.parse("2026-12-25T12:00:00Z");
    private static final EngineKey KEY = new EngineKey("credito-dmn");

    private static CompiledKieSnapshot snap(int version, AuditPolicy ap) {
        CompiledKieSnapshotMetadata meta = new CompiledKieSnapshotMetadata(
            KEY, KieRuntimeIdentity.ENGINE_TYPE, version, "sha-" + version,
            "https://ns/dmn", "CreditoDMN", List.of("Decisao"), 1.0, NOW, ap
        );
        return () -> meta;
    }

    @Test
    void deveExecutarShadowRetornandoChampionEMascararPiiAntesDaAuditoria() {
        InMemoryAtomicKieSnapshotStore store = new InMemoryAtomicKieSnapshotStore();
        InMemoryKieExperimentSlotStore slotStore = new InMemoryKieExperimentSlotStore();
        AuditPolicy ap = new AuditPolicy(true, 1.0, 90, MaskingStrategy.REDACT, List.of("cpf"));
        CompiledKieSnapshot v1 = snap(1, ap);
        CompiledKieSnapshot v2 = snap(2, ap);
        store.tryApplyMonotonic(v1, "e1");
        slotStore.tryApplySlot(new ActiveKieExperimentSlot(
            new ExperimentPolicy("exp-1", "APACHE_KIE_DMN", "credito-dmn", ExperimentMode.SHADOW, 1, 2, 0, null, 1L, ExperimentStatus.ACTIVE),
            v1, v2
        ), "ev-1");

        CompiledKieDmnEvaluatorPort evaluator = mock(CompiledKieDmnEvaluatorPort.class);
        when(evaluator.evaluate(any(), any(), any())).thenReturn(new KieEvaluationResult(
            "https://ns/dmn", "CreditoDMN", false, 1500L,
            Map.of("Decisao", "APROVADO"),
            List.of(new KieDecisionOutcome("d1", "Decisao", "SUCCEEDED", "APROVADO", List.of())),
            List.of()
        ));
        KieShadowEvaluationDispatcherPort shadow = mock(KieShadowEvaluationDispatcherPort.class);
        KieAuditEventDispatcherPort audit = mock(KieAuditEventDispatcherPort.class);

        KieRuntimeEvaluationService svc = new KieRuntimeEvaluationService(
            KieRuntimeIdentity.create("credito-dmn", "pod-dmn-1", NOW), store, evaluator,
            KieRuntimeMetricsPort.NOOP, KieExecutionRateTrackerPort.NOOP, " n1 ", " ns1 "
        );
        svc.configureOnda2(slotStore, shadow, audit, "salt", true);

        KieEvaluationOutcome out = svc.evaluate(new KieEvaluationCommand(Map.of("score", 750, "cpf", "11122233344"), List.of(), "k1", "corr-1"));
        assertThat(out.ruleVersion()).isEqualTo(1);
        assertThat(out.variant()).isEqualTo("CHAMPION");
        assertThat(out.decisionId()).isNotBlank();
        verify(shadow).dispatch(any(), any(), any(), any(), any(), any(), any(), any(Boolean.class), any(Double.class));

        ArgumentCaptor<DecisionAuditRecord> captor = ArgumentCaptor.forClass(DecisionAuditRecord.class);
        verify(audit).enqueue(captor.capture());
        assertThat(captor.getValue().inputMasked()).containsEntry("cpf", "***");
        assertThat(captor.getValue().trace()).hasSize(1);
        Map<String, Object> dt = captor.getValue().trace().getFirst();
        assertThat(dt).containsEntry("decisionId", "d1")
            .containsEntry("decisionName", "Decisao")
            .containsEntry("status", "SUCCEEDED");
        assertThat(svc.getInfo().nodeName()).isEqualTo("n1");
        assertThat(svc.getInfo().podNamespace()).isEqualTo("ns1");
    }

    @Test
    void deveExecutarSplitDeterministicoECobrirZeroCemPorcento() {
        InMemoryAtomicKieSnapshotStore store = new InMemoryAtomicKieSnapshotStore();
        InMemoryKieExperimentSlotStore slotStore = new InMemoryKieExperimentSlotStore();
        CompiledKieSnapshot v1 = snap(1, AuditPolicy.DEFAULT);
        CompiledKieSnapshot v2 = snap(2, AuditPolicy.DEFAULT);
        slotStore.tryApplySlot(new ActiveKieExperimentSlot(
            new ExperimentPolicy("exp-2", "APACHE_KIE_DMN", "credito-dmn", ExperimentMode.SPLIT, 1, 2, 50, "clienteId", 1L, ExperimentStatus.ACTIVE),
            v1, v2
        ), "ev-2");

        CompiledKieDmnEvaluatorPort evaluator = mock(CompiledKieDmnEvaluatorPort.class);
        when(evaluator.evaluate(any(), any(), any())).thenReturn(new KieEvaluationResult(
            "https://ns/dmn", "CreditoDMN", false, 1000L, Map.of("Decisao", "OK"), List.of(), List.of()
        ));
        KieShadowEvaluationDispatcherPort shadow = mock(KieShadowEvaluationDispatcherPort.class);
        KieAuditEventDispatcherPort audit = mock(KieAuditEventDispatcherPort.class);
        KieRuntimeEvaluationService svc = new KieRuntimeEvaluationService(
            KieRuntimeIdentity.create("credito-dmn", "pod-dmn-1", NOW), store, evaluator,
            KieRuntimeMetricsPort.NOOP, KieExecutionRateTrackerPort.NOOP, "  ", "  "
        );
        svc.configureOnda2(slotStore, shadow, audit, "salt", false);

        KieEvaluationOutcome a = svc.evaluate(new KieEvaluationCommand(Map.of("clienteId", "cli-99"), List.of(), null, "c1"));
        KieEvaluationOutcome b = svc.evaluate(new KieEvaluationCommand(Map.of("clienteId", "cli-99"), List.of(), null, "c2"));
        assertThat(a.variant()).isEqualTo(b.variant());
        assertThat(a.ruleVersion()).isEqualTo(b.ruleVersion());
        verify(shadow, never()).dispatch(any(), any(), any(), any(), any(), any(), any(), any(Boolean.class), any(Double.class));
        ArgumentCaptor<DecisionAuditRecord> captor = ArgumentCaptor.forClass(DecisionAuditRecord.class);
        verify(audit, org.mockito.Mockito.times(2)).enqueue(captor.capture());
        assertThat(captor.getValue().trace()).isEmpty();
        assertThat(svc.getInfo().nodeName()).isNull();
        assertThat(svc.getInfo().podNamespace()).isNull();

        // SPLIT 50% sobre múltiplas chaves deve exercitar CHAMPION (v1) e CHALLENGER (v2)
        slotStore.tryApplySlot(new ActiveKieExperimentSlot(
            new ExperimentPolicy("e50", "APACHE_KIE_DMN", "credito-dmn", ExperimentMode.SPLIT, 1, 2, 50, "clienteId", 2L, ExperimentStatus.ACTIVE), v1, v2), "ev-50");
        boolean sawChampion = false;
        boolean sawChallenger = false;
        for (int i = 0; i < 50; i++) {
            String key = "cli-" + i;
            KieEvaluationOutcome r = svc.evaluate(new KieEvaluationCommand(Map.of("clienteId", key), List.of(), key, "cid-" + i));
            if ("CHAMPION".equals(r.variant())) {
                assertThat(r.ruleVersion()).isEqualTo(1);
                sawChampion = true;
            } else {
                assertThat(r.variant()).isEqualTo("CHALLENGER");
                assertThat(r.ruleVersion()).isEqualTo(2);
                sawChallenger = true;
            }
        }
        assertThat(sawChampion).isTrue();
        assertThat(sawChallenger).isTrue();
    }

    @Test
    void deveIgnorarAuditoriaDesabilitadaSampleZeroEUsarFallbacksNoop() {
        InMemoryAtomicKieSnapshotStore store = new InMemoryAtomicKieSnapshotStore();
        InMemoryKieExperimentSlotStore slotStore = new InMemoryKieExperimentSlotStore();
        AuditPolicy disabled = new AuditPolicy(false, 1.0, 90, MaskingStrategy.REDACT, List.of());
        store.tryApplyMonotonic(snap(1, disabled), "e1");
        slotStore.tryApplySlot(new ActiveKieExperimentSlot(
            new ExperimentPolicy("es", "APACHE_KIE_DMN", "credito-dmn", ExperimentMode.SHADOW, 1, 2, 0, null, 1L, ExperimentStatus.STOPPED),
            snap(1, disabled), snap(2, disabled)), "e-stop");

        CompiledKieDmnEvaluatorPort evaluator = mock(CompiledKieDmnEvaluatorPort.class);
        when(evaluator.evaluate(any(), any(), any())).thenReturn(new KieEvaluationResult(
            "https://ns/dmn", "CreditoDMN", false, 1000L, Map.of("Decisao", "OK"), List.of(), List.of()
        ));
        KieAuditEventDispatcherPort audit = mock(KieAuditEventDispatcherPort.class);
        KieRuntimeEvaluationService svc = new KieRuntimeEvaluationService(
            KieRuntimeIdentity.create("credito-dmn", "pod-dmn-1", NOW), store, evaluator,
            KieRuntimeMetricsPort.NOOP, KieExecutionRateTrackerPort.NOOP, null, null
        );
        svc.configureOnda2(slotStore, null, audit, null, true);

        svc.evaluate(new KieEvaluationCommand(Map.of(), List.of(), null, null));
        verify(audit, never()).enqueue(any());

        store.tryApplyMonotonic(snap(2, new AuditPolicy(true, 0.0, 90, MaskingStrategy.REDACT, List.of())), "e-zero");
        svc.evaluate(new KieEvaluationCommand(Map.of(), List.of(), null, null));
        verify(audit, never()).enqueue(any());

        svc.configureOnda2(null, null, null, null, false);
        assertThat(svc.evaluate(new KieEvaluationCommand(Map.of(), List.of(), null, null)).ruleVersion()).isEqualTo(2);

        // sampleRate parcial (< 1.0)
        store.tryApplyMonotonic(snap(3, new AuditPolicy(true, 0.5, 90, MaskingStrategy.REDACT, List.of())), "e-half");
        svc.configureOnda2(null, null, audit, "s", false);
        for (int i = 0; i < 40; i++) {
            svc.evaluate(new KieEvaluationCommand(Map.of(), List.of(), null, "c-" + i));
        }
        verify(audit, org.mockito.Mockito.atLeastOnce()).enqueue(any());
        verify(audit, org.mockito.Mockito.atMost(39)).enqueue(any());
    }

    @Test
    void deveCobrirDefaultsENoopPortsKie() {
        CompiledKieSnapshotMetadata meta = new CompiledKieSnapshotMetadata(
            KEY, KieRuntimeIdentity.ENGINE_TYPE, 1, "  sha  ", "https://ns", "Mod", List.of("D1"), 0.5, NOW, null
        );
        assertThat(meta.auditPolicy()).isEqualTo(AuditPolicy.DEFAULT);
        assertThat(meta.checksumSha256()).isEqualTo("  sha  ");

        KieDmnSnapshotCandidate cand = new KieDmnSnapshotCandidate("  ", KEY, 1, "<dmn/>", "  sha  ", NOW, null);
        assertThat(cand.eventId()).isNull();
        assertThat(cand.auditPolicy()).isEqualTo(AuditPolicy.DEFAULT);

        KieEvaluationOutcome out = new KieEvaluationOutcome(KEY, KieRuntimeIdentity.ENGINE_TYPE, 1, "pod-1", "ns", "m", false, 1.0, null, List.of(), List.of(), "d1", "   ");
        assertThat(out.outputs()).isEmpty();
        assertThat(out.variant()).isEqualTo("CHAMPION");
        assertThat(new KieEvaluationOutcome(KEY, KieRuntimeIdentity.ENGINE_TYPE, 1, "pod-1", "ns", "m", false, 1.0, Map.of("a", 1), List.of(), List.of(), "d1", null).variant()).isEqualTo("CHAMPION");
        assertThat(new KieEvaluationOutcome(KEY, "  ", 1, "pod-1", "ns", "m", false, 1.0, Map.of("a", 1), List.of(), List.of(), "d1", null).engineType())
            .isEqualTo(KieRuntimeIdentity.ENGINE_TYPE);
        assertThat(new KieEvaluationOutcome(KEY, null, 1, "pod-1", "ns", "m", false, 1.0, Map.of("a", 1), null, null, "d1", null).decisions())
            .isEmpty();

        KieRuntimeState sNeg = new KieRuntimeState(KEY, KieRuntimeIdentity.ENGINE_TYPE, "pod-1", false, null, null, null, null, null, null, null, NOW, -3L, " ", " ");
        assertThat(sNeg.executionsLastMinute()).isZero();
        assertThat(sNeg.nodeName()).isNull();
        assertThat(sNeg.podNamespace()).isNull();
        KieRuntimeState sPos = new KieRuntimeState(KEY, KieRuntimeIdentity.ENGINE_TYPE, "pod-1", true, 1, "sha", "ns", "m", 1, 1.0, NOW, NOW, 5L, " n1 ", " ns1 ");
        assertThat(sPos.executionsLastMinute()).isEqualTo(5L);
        assertThat(sPos.nodeName()).isEqualTo("n1");
        assertThat(sPos.podNamespace()).isEqualTo("ns1");

        String exact120 = "a".repeat(120);
        KieRuntimeHeartbeat hb = new KieRuntimeHeartbeat(
            KieRuntimeIdentity.ENGINE_TYPE, KEY, exact120, 1, NOW, NOW, null, 0.0, 0L, " ", " n1 ", " ns1 "
        );
        assertThat(hb.instanceId()).hasSize(120);
        assertThat(hb.lifecycleState()).isEqualTo("RUNNING");
        assertThat(hb.nodeName()).isEqualTo("n1");
        assertThat(hb.podNamespace()).isEqualTo("ns1");
        assertThat(new KieRuntimeHeartbeat(KieRuntimeIdentity.ENGINE_TYPE, KEY, "pod", 1, NOW, NOW, "  ", null, 0L, null, "  ", "  ").hostAddress()).isNull();

        assertThat(KieExperimentSlotStorePort.NOOP.activeSlot()).isEmpty();
        assertThat(KieExperimentSlotStorePort.NOOP.findCachedVersion(1)).isEmpty();
        assertThat(KieExperimentSlotStorePort.NOOP.containsExperimentEventId("e")).isFalse();
        assertThat(KieExperimentSlotStorePort.NOOP.tryApplySlot(null, "e")).isFalse();
        assertThat(KieExperimentSlotStorePort.NOOP.clearSlotIfNewer(1L, "e")).isFalse();

        EmitKieHeartbeatUseCase legacyHb = new EmitKieHeartbeatUseCase() {
            @Override public boolean emitCurrentState() { return true; }
        };
        assertThat(legacyHb.emitShutdown()).isFalse();
    }
}
