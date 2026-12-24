package com.plataformadecisao.kieruntime.evaluation.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.plataformadecisao.core.engine.EngineKey;
import com.plataformadecisao.kieruntime.evaluation.KieRuntimeTestFixtures;
import com.plataformadecisao.kieruntime.evaluation.domain.exception.KieEngineNotReadyException;
import com.plataformadecisao.kieruntime.evaluation.domain.model.CompiledKieSnapshot;
import com.plataformadecisao.kieruntime.evaluation.domain.model.CompiledKieSnapshotMetadata;
import com.plataformadecisao.kieruntime.evaluation.domain.model.KieDecisionOutcome;
import com.plataformadecisao.kieruntime.evaluation.domain.model.KieEvaluationCommand;
import com.plataformadecisao.kieruntime.evaluation.domain.model.KieEvaluationOutcome;
import com.plataformadecisao.kieruntime.evaluation.domain.model.KieEvaluationResult;
import com.plataformadecisao.kieruntime.evaluation.domain.model.KieMessageOutcome;
import com.plataformadecisao.kieruntime.evaluation.domain.model.KieRuntimeIdentity;
import com.plataformadecisao.kieruntime.evaluation.domain.model.KieRuntimeState;
import com.plataformadecisao.kieruntime.evaluation.domain.port.out.CompiledKieDmnEvaluatorPort;
import com.plataformadecisao.kieruntime.evaluation.domain.port.out.CompiledKieSnapshotStorePort;
import com.plataformadecisao.kieruntime.evaluation.domain.port.out.KieRuntimeMetricsPort;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class KieRuntimeEvaluationServiceTest {

    private KieRuntimeIdentity identity;
    private CompiledKieSnapshotStorePort snapshotStore;
    private CompiledKieDmnEvaluatorPort evaluatorPort;
    private KieRuntimeMetricsPort metricsPort;
    private KieRuntimeEvaluationService service;

    @BeforeEach
    void setUp() {
        identity = KieRuntimeIdentity.create(KieRuntimeTestFixtures.ENGINE_KEY, "kie-1", KieRuntimeTestFixtures.NOW);
        snapshotStore = mock(CompiledKieSnapshotStorePort.class);
        evaluatorPort = mock(CompiledKieDmnEvaluatorPort.class);
        metricsPort = mock(KieRuntimeMetricsPort.class);
        service = new KieRuntimeEvaluationService(identity, snapshotStore, evaluatorPort, metricsPort);
    }

    private static CompiledKieSnapshot activeSnapshot() {
        CompiledKieSnapshotMetadata meta = new CompiledKieSnapshotMetadata(
            new EngineKey(KieRuntimeTestFixtures.ENGINE_KEY),
            KieRuntimeIdentity.ENGINE_TYPE,
            3,
            "sha-v3",
            KieRuntimeTestFixtures.MODEL_NAMESPACE,
            KieRuntimeTestFixtures.MODEL_NAME,
            List.of("DecisaoFinal", "PontuacaoParcial"),
            45.67,
            KieRuntimeTestFixtures.NOW
        );
        return () -> meta;
    }

    @Test
    @DisplayName("CT-02: Deve lançar ENGINE_NOT_READY e retornar state vazio antes da 1ª carga")
    void deveRetornarEstadoVazioELancarNotReady() {
        when(snapshotStore.current()).thenReturn(Optional.empty());

        KieRuntimeState state = service.getInfo();
        assertThat(state.snapshotLoaded()).isFalse();
        assertThat(state.engineType()).isEqualTo("APACHE_KIE_DMN");
        assertThat(state.activeVersion()).isNull();
        assertThat(state.decisionCount()).isNull();
        assertThat(state.compilationTimeMs()).isNull();
        assertThat(state.startedAt()).isEqualTo(KieRuntimeTestFixtures.NOW);

        assertThatThrownBy(() -> service.evaluate(new KieEvaluationCommand(Map.of("idade", 30), List.of())))
            .isInstanceOf(KieEngineNotReadyException.class)
            .hasMessageContaining(KieRuntimeTestFixtures.ENGINE_KEY);
    }

    @Test
    @DisplayName("CT-04: Deve avaliar snapshot pré-compilado, calcular evaluationTimeMs e registrar métricas")
    void deveAvaliarSnapshotPreCompiladoERetornarMetadados() {
        CompiledKieSnapshot snapshot = activeSnapshot();
        Map<String, Object> input = Map.of("idade", 30, "renda", 6000);
        KieEvaluationResult result = new KieEvaluationResult(
            KieRuntimeTestFixtures.MODEL_NAMESPACE,
            KieRuntimeTestFixtures.MODEL_NAME,
            false,
            1543L,
            Map.of("DecisaoFinal", "APROVADO"),
            List.of(new KieDecisionOutcome("d1", "DecisaoFinal", "SUCCEEDED", "APROVADO", List.of())),
            List.of(new KieMessageOutcome("INFO", "INFO", "d1", "ok"))
        );

        when(snapshotStore.current()).thenReturn(Optional.of(snapshot));
        when(evaluatorPort.evaluate(snapshot, input, List.of("DecisaoFinal"))).thenReturn(result);

        KieEvaluationOutcome outcome = service.evaluate(new KieEvaluationCommand(input, List.of("DecisaoFinal")));

        assertThat(outcome.engineKey().value()).isEqualTo(KieRuntimeTestFixtures.ENGINE_KEY);
        assertThat(outcome.engineType()).isEqualTo("APACHE_KIE_DMN");
        assertThat(outcome.ruleVersion()).isEqualTo(3);
        assertThat(outcome.instanceId()).isEqualTo("kie-1");
        assertThat(outcome.hasErrors()).isFalse();
        assertThat(outcome.evaluationTimeMs()).isEqualTo(1.543);
        assertThat(outcome.outputs()).containsEntry("DecisaoFinal", "APROVADO");
        assertThat(outcome.decisions()).hasSize(1);
        assertThat(outcome.messages()).hasSize(1);
        verify(metricsPort).recordEvaluation(KieRuntimeTestFixtures.ENGINE_KEY, false, 1543L);

        KieRuntimeState state = service.getInfo();
        assertThat(state.snapshotLoaded()).isTrue();
        assertThat(state.activeVersion()).isEqualTo(3);
        assertThat(state.checksumSha256()).isEqualTo("sha-v3");
        assertThat(state.modelNamespace()).isEqualTo(KieRuntimeTestFixtures.MODEL_NAMESPACE);
        assertThat(state.modelName()).isEqualTo(KieRuntimeTestFixtures.MODEL_NAME);
        assertThat(state.decisionCount()).isEqualTo(2);
        assertThat(state.compilationTimeMs()).isEqualTo(45.67);
        assertThat(state.loadedAt()).isEqualTo(KieRuntimeTestFixtures.NOW);
    }

    @Test
    @DisplayName("US-016/US-017: Deve contar execuções do último minuto e expor metadados de nó/namespace")
    void deveContarExecucoesUltimoMinutoEExporMetadadosDeNo() {
        var tracker = new com.plataformadecisao.kieruntime.evaluation.adapter.out.memory.InMemoryKieExecutionRateTrackerAdapter(
            java.time.Clock.fixed(KieRuntimeTestFixtures.NOW, java.time.ZoneOffset.UTC)
        );
        KieRuntimeEvaluationService tracked = new KieRuntimeEvaluationService(
            identity, snapshotStore, evaluatorPort, metricsPort, tracker, " node-dmn-1 ", " prod "
        );
        CompiledKieSnapshot snapshot = activeSnapshot();
        Map<String, Object> input = Map.of("idade", 30);
        KieEvaluationResult result = new KieEvaluationResult(
            KieRuntimeTestFixtures.MODEL_NAMESPACE, KieRuntimeTestFixtures.MODEL_NAME, false, 500L,
            Map.of("DecisaoFinal", "APROVADO"), List.of(), List.of()
        );
        when(snapshotStore.current()).thenReturn(Optional.of(snapshot));
        when(evaluatorPort.evaluate(snapshot, input, List.of())).thenReturn(result);

        tracked.evaluate(new KieEvaluationCommand(input, List.of()));
        tracked.evaluate(new KieEvaluationCommand(input, List.of()));

        KieRuntimeState state = tracked.getInfo();
        assertThat(state.executionsLastMinute()).isEqualTo(2L);
        assertThat(state.nodeName()).isEqualTo("node-dmn-1");
        assertThat(state.podNamespace()).isEqualTo("prod");
    }
}
