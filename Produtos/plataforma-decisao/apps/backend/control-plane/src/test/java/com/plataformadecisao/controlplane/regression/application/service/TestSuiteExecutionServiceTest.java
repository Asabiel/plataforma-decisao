package com.plataformadecisao.controlplane.regression.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.plataformadecisao.controlplane.engine.domain.model.DecisionEngine;
import com.plataformadecisao.controlplane.engine.domain.port.out.EngineRepositoryPort;
import com.plataformadecisao.controlplane.kiedmn.domain.model.EngineType;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnDraft;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnEvaluationResult;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnModelSummary;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieEngine;
import com.plataformadecisao.controlplane.kiedmn.domain.model.PublishedKieDmnSnapshot;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieDmnDraftRepositoryPort;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieDmnEvaluatorPort;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieEngineRepositoryPort;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KiePublishedSnapshotReaderPort;
import com.plataformadecisao.controlplane.regression.domain.exception.RegressionExceptions.InvalidScenarioException;
import com.plataformadecisao.controlplane.regression.domain.exception.RegressionExceptions.RegressionGateFailedException;
import com.plataformadecisao.controlplane.regression.domain.model.TestScenario;
import com.plataformadecisao.controlplane.regression.domain.model.TestSuiteRun;
import com.plataformadecisao.controlplane.regression.domain.port.out.RegressionMetricsPort;
import com.plataformadecisao.controlplane.regression.domain.port.out.TestScenarioRepositoryPort;
import com.plataformadecisao.controlplane.regression.domain.port.out.TestSuiteRunRepositoryPort;
import com.plataformadecisao.controlplane.ruleset.domain.model.RuleDraft;
import com.plataformadecisao.controlplane.ruleset.domain.port.out.RuleDraftRepositoryPort;
import com.plataformadecisao.controlplane.sandbox.domain.model.PublishedRuleSnapshot;
import com.plataformadecisao.controlplane.sandbox.domain.port.out.PublishedSnapshotReaderPort;
import com.plataformadecisao.core.engine.EngineContract;
import com.plataformadecisao.core.engine.EngineKey;
import com.plataformadecisao.core.engine.FieldType;
import com.plataformadecisao.core.engine.InputFieldDefinition;
import com.plataformadecisao.core.engine.OutputFieldDefinition;
import com.plataformadecisao.core.rule.ConditionOperator;
import com.plataformadecisao.core.rule.DecisionRule;
import com.plataformadecisao.core.rule.DecisionTableDefinition;
import com.plataformadecisao.core.rule.HitPolicy;
import com.plataformadecisao.core.rule.RuleCondition;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class TestSuiteExecutionServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-24T12:00:00Z");
    private static final EngineKey KEY = new EngineKey("credito-pf");
    private static final EngineContract CONTRACT = new EngineContract(
        List.of(new InputFieldDefinition("score", FieldType.NUMBER, true, "Score")),
        List.of(new OutputFieldDefinition("decisao", FieldType.STRING, "Decisão"))
    );
    private static final DecisionTableDefinition TABLE = new DecisionTableDefinition(
        HitPolicy.FIRST,
        List.of(
            new DecisionRule("r1", 1, 10, "Aprova", true,
                List.of(new RuleCondition("score", ConditionOperator.GREATER_OR_EQUAL, new BigDecimal("700"))),
                Map.of("decisao", "APROVADO")),
            new DecisionRule("fb", 2, 1, "Fallback", true, List.of(), Map.of("decisao", "REPROVADO"))
        ),
        Map.of("decisao", "REPROVADO")
    );

    private TestScenarioRepositoryPort scenarioRepository;
    private TestSuiteRunRepositoryPort runRepository;
    private EngineRepositoryPort engineRepository;
    private RuleDraftRepositoryPort draftRepository;
    private PublishedSnapshotReaderPort snapshotReader;
    private KieEngineRepositoryPort kieEngineRepository;
    private KieDmnDraftRepositoryPort kieDraftRepository;
    private KiePublishedSnapshotReaderPort kieSnapshotReader;
    private KieDmnEvaluatorPort kieEvaluator;
    private RegressionMetricsPort metricsPort;
    private TestSuiteExecutionService service;

    @BeforeEach
    void setUp() {
        scenarioRepository = mock(TestScenarioRepositoryPort.class);
        runRepository = mock(TestSuiteRunRepositoryPort.class);
        engineRepository = mock(EngineRepositoryPort.class);
        draftRepository = mock(RuleDraftRepositoryPort.class);
        snapshotReader = mock(PublishedSnapshotReaderPort.class);
        kieEngineRepository = mock(KieEngineRepositoryPort.class);
        kieDraftRepository = mock(KieDmnDraftRepositoryPort.class);
        kieSnapshotReader = mock(KiePublishedSnapshotReaderPort.class);
        kieEvaluator = mock(KieDmnEvaluatorPort.class);
        metricsPort = mock(RegressionMetricsPort.class);
        service = new TestSuiteExecutionService(
            scenarioRepository, runRepository, engineRepository, draftRepository, snapshotReader,
            kieEngineRepository, kieDraftRepository, kieSnapshotReader, kieEvaluator, metricsPort,
            Clock.fixed(NOW, ZoneOffset.UTC), () -> "run-1"
        );
        when(runRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    @DisplayName("Deve executar suíte nativa em DRAFT e PUBLISHED e detectar falhas com diff")
    void deveExecutarSuiteNativa() {
        DecisionEngine engine = new DecisionEngine("e1", KEY, "Crédito", "Desc", CONTRACT, 1, 1L, NOW, NOW);
        when(engineRepository.findByEngineKey(KEY)).thenReturn(Optional.of(engine));
        when(draftRepository.findByEngineKey(KEY)).thenReturn(Optional.of(new RuleDraft("d1", KEY, TABLE, 1, 2L, "ana", NOW, NOW)));

        TestScenario ok = new TestScenario("s1", "NATIVE", "credito-pf", "OK", null,
            Map.of("score", 750), Map.of("decisao", "APROVADO"), true, true, "MANUAL", 0L, "ana", NOW, NOW);
        TestScenario fail = new TestScenario("s2", "NATIVE", "credito-pf", "Fail", null,
            Map.of("score", 500), Map.of("decisao", "APROVADO"), true, true, "MANUAL", 0L, "ana", NOW, NOW);
        when(scenarioRepository.findEnabled("NATIVE", "credito-pf")).thenReturn(List.of(ok, fail));

        TestSuiteRun run = service.runNative("credito-pf", "DRAFT", null, "ana");
        assertThat(run.status()).isEqualTo(TestSuiteRun.STATUS_FAILED);
        assertThat(run.passedCount()).isEqualTo(1);
        assertThat(run.failedCount()).isEqualTo(1);
        assertThat(run.results().get(1).fieldDiffs()).containsKey("decisao");
        verify(metricsPort).recordRun(run);

        when(scenarioRepository.findEnabled("NATIVE", "credito-pf")).thenReturn(List.of(ok));
        when(snapshotReader.findByEngineKeyAndVersion(KEY, 1))
            .thenReturn(Optional.of(new PublishedRuleSnapshot(KEY, 1, CONTRACT, TABLE)));
        TestSuiteRun pubRun = service.runNative("credito-pf", "PUBLISHED", 1, "ana");
        assertThat(pubRun.status()).isEqualTo(TestSuiteRun.STATUS_PASSED);
        assertThat(pubRun.targetVersion()).isEqualTo(1);
        assertThat(pubRun.durationMs()).isGreaterThanOrEqualTo(1L);

        // target nulo/vazio -> default DRAFT, matched mismatch e erro de runtime
        TestScenario mismatchMatched = new TestScenario("s3", "NATIVE", "credito-pf", "NoMatch", null,
            Map.of("score", 750), Map.of("decisao", "APROVADO"), false, true, "MANUAL", 0L, "ana", NOW, NOW);
        TestScenario badInput = new TestScenario("s4", "NATIVE", "credito-pf", "BadInput", null,
            Map.of("score", "abc"), Map.of("decisao", "APROVADO"), true, true, "MANUAL", 0L, "ana", NOW, NOW);
        when(scenarioRepository.findEnabled("NATIVE", "credito-pf")).thenReturn(List.of(mismatchMatched, badInput));
        TestSuiteRun edgeRun = service.runNative("credito-pf", null, null, "ana");
        assertThat(edgeRun.target()).isEqualTo("DRAFT");
        assertThat(edgeRun.failedCount()).isEqualTo(2);
        assertThat(edgeRun.results().get(0).fieldDiffs()).containsKey("matched");
        assertThat(edgeRun.results().get(1).errorMessage()).isNotBlank();
    }

    @Test
    @DisplayName("Deve executar suíte KIE DMN e validar erros")
    void deveExecutarSuiteKie() {
        KieEngine kie = new KieEngine("k1", KEY, EngineType.APACHE_KIE_DMN, "DMN", "Desc", "https://pd.local/ns", "m", 1, 1L, NOW, NOW);
        when(kieEngineRepository.findByEngineKey(KEY)).thenReturn(Optional.of(kie));
        when(kieDraftRepository.findByEngineKey(KEY)).thenReturn(Optional.of(
            new KieDmnDraft("kd1", KEY, "<definitions/>", new KieDmnModelSummary("https://pd.local/ns", "m", List.of(), List.of()), 14, 1, 2L, "ana", NOW, NOW)
        ));
        TestScenario s1 = new TestScenario("s1", "APACHE_KIE_DMN", "credito-pf", "DMN OK", null,
            Map.of("score", 800), Map.of("decisao", "APROVADO"), true, true, "SCESIM", 0L, "ana", NOW, NOW);
        when(scenarioRepository.findEnabled("APACHE_KIE_DMN", "credito-pf")).thenReturn(List.of(s1));
        when(kieEvaluator.evaluate(any(), any(), any())).thenReturn(
            new KieDmnEvaluationResult("https://pd.local/ns", "m", List.of(), Map.of("decisao", "APROVADO"), List.of(), false, 5L)
        );

        TestSuiteRun run = service.runKie("credito-pf", "DRAFT", null, "ana");
        assertThat(run.status()).isEqualTo(TestSuiteRun.STATUS_PASSED);
        assertThat(run.durationMs()).isGreaterThanOrEqualTo(1L);

        when(kieSnapshotReader.findLatestByEngineKey(KEY)).thenReturn(Optional.of(
            new PublishedKieDmnSnapshot("credito-pf", 1, "<definitions/>")
        ));
        TestSuiteRun pubRun = service.runKie("credito-pf", "PUBLISHED", null, "ana");
        assertThat(pubRun.targetVersion()).isEqualTo(1);

        when(kieSnapshotReader.findByEngineKeyAndVersion(KEY, 2)).thenReturn(Optional.of(
            new PublishedKieDmnSnapshot("credito-pf", 2, "<definitions/>")
        ));
        when(kieEvaluator.evaluate(any(), any(), any())).thenReturn(
            new KieDmnEvaluationResult("https://pd.local/ns", "m", List.of(), Map.of("decisao", "APROVADO"), List.of(), true, 5L)
        );
        TestSuiteRun errRun = service.runKie("credito-pf", "PUBLISHED", 2, "ana");
        assertThat(errRun.status()).isEqualTo(TestSuiteRun.STATUS_FAILED);
        assertThat(errRun.results().getFirst().fieldDiffs()).containsKey("dmnErrors");

        when(kieEvaluator.evaluate(any(), any(), any())).thenThrow(new IllegalStateException("FEEL fail"));
        TestSuiteRun throwRun = service.runKie("credito-pf", "DRAFT", null, "ana");
        assertThat(throwRun.failedCount()).isEqualTo(1);
        assertThat(throwRun.results().getFirst().errorMessage()).contains("FEEL fail");

        when(runRepository.findPage("NATIVE", "credito-pf", 0, 1)).thenReturn(List.of(errRun));
        assertThat(service.listRuns("NATIVE", "credito-pf", 0, 1)).hasSize(1);
        when(runRepository.findPage("NATIVE", "credito-pf", 0, 100)).thenReturn(List.of());
        assertThat(service.listRuns("NATIVE", "credito-pf", 0, 100)).isEmpty();
        when(runRepository.count("NATIVE", "credito-pf")).thenReturn(3L);
        assertThat(service.countRuns("NATIVE", "credito-pf")).isEqualTo(3L);
    }

    @Test
    @DisplayName("Deve aplicar gate de regressão por checksum e status PASSED")
    void deveAplicarGateRegressao() {
        when(runRepository.findLatestForTarget("NATIVE", "credito-pf", "DRAFT")).thenReturn(Optional.empty());
        assertThat(service.enforceGateOrReturnRunId("NATIVE", "credito-pf", false, "sha-1")).isNull();
        assertThatThrownBy(() -> service.enforceGateOrReturnRunId("NATIVE", "credito-pf", true, "sha-1"))
            .isInstanceOf(RegressionGateFailedException.class);

        TestSuiteRun stale = new TestSuiteRun("run-old", "NATIVE", "credito-pf", "DRAFT", 1, "sha-old",
            TestSuiteRun.STATUS_PASSED, 1, 1, 0, 10L, List.of(), "ana", NOW);
        when(runRepository.findLatestForTarget("NATIVE", "credito-pf", "DRAFT")).thenReturn(Optional.of(stale));
        assertThatThrownBy(() -> service.enforceGateOrReturnRunId("NATIVE", "credito-pf", true, "sha-new"))
            .isInstanceOf(RegressionGateFailedException.class);

        TestSuiteRun fresh = new TestSuiteRun("run-ok", "NATIVE", "credito-pf", "DRAFT", 1, "sha-new",
            TestSuiteRun.STATUS_PASSED, 1, 1, 0, 10L, List.of(), "ana", NOW);
        when(runRepository.findLatestForTarget("NATIVE", "credito-pf", "DRAFT")).thenReturn(Optional.of(fresh));
        assertThat(service.enforceGateOrReturnRunId("NATIVE", "credito-pf", true, "sha-new")).isEqualTo("run-ok");
    }

    @Test
    @DisplayName("Deve validar target inválido e ausencia de cenários habilitados")
    void deveValidarErros() {
        DecisionEngine engine = new DecisionEngine("e1", KEY, "Crédito", "Desc", CONTRACT, null, 0L, NOW, NOW);
        when(engineRepository.findByEngineKey(KEY)).thenReturn(Optional.of(engine));
        when(scenarioRepository.findEnabled("NATIVE", "credito-pf")).thenReturn(List.of());
        assertThatThrownBy(() -> service.runNative("credito-pf", "DRAFT", null, "ana"))
            .isInstanceOf(InvalidScenarioException.class)
            .extracting("code").isEqualTo("NO_ENABLED_SCENARIOS");

        TestScenario s1 = new TestScenario("s1", "NATIVE", "credito-pf", "S1", null,
            Map.of("score", 800), Map.of("decisao", "APROVADO"), true, true, "MANUAL", 0L, "ana", NOW, NOW);
        when(scenarioRepository.findEnabled("NATIVE", "credito-pf")).thenReturn(List.of(s1));
        assertThatThrownBy(() -> service.runNative("credito-pf", "INVALID", null, "ana"))
            .isInstanceOf(InvalidScenarioException.class);

        assertThatThrownBy(() -> service.listRuns("NATIVE", "credito-pf", -1, 10))
            .isInstanceOf(InvalidScenarioException.class);
        assertThatThrownBy(() -> service.listRuns("NATIVE", "credito-pf", 0, 0))
            .isInstanceOf(InvalidScenarioException.class);
        assertThatThrownBy(() -> service.listRuns("NATIVE", "credito-pf", 0, 101))
            .isInstanceOf(InvalidScenarioException.class);

        // Motores, rascunhos e snapshots ausentes
        when(engineRepository.findByEngineKey(KEY)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.runNative("credito-pf", "DRAFT", null, "ana"))
            .isInstanceOf(com.plataformadecisao.controlplane.engine.domain.exception.EngineNotFoundException.class);

        when(engineRepository.findByEngineKey(KEY)).thenReturn(Optional.of(engine));
        when(scenarioRepository.findEnabled("NATIVE", "credito-pf")).thenReturn(List.of(s1));
        when(draftRepository.findByEngineKey(KEY)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.runNative("credito-pf", "DRAFT", null, "ana"))
            .isInstanceOf(com.plataformadecisao.controlplane.ruleset.domain.exception.RuleDraftNotFoundException.class);

        when(snapshotReader.findByEngineKeyAndVersion(KEY, 9)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.runNative("credito-pf", "PUBLISHED", 9, "ana"))
            .isInstanceOf(com.plataformadecisao.controlplane.sandbox.domain.exception.PublishedSnapshotNotFoundException.class);

        when(snapshotReader.findLatestByEngineKey(KEY)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.runNative("credito-pf", "PUBLISHED", null, "ana"))
            .isInstanceOf(com.plataformadecisao.controlplane.sandbox.domain.exception.PublishedSnapshotNotFoundException.class);

        when(kieEngineRepository.findByEngineKey(KEY)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.runKie("credito-pf", "DRAFT", null, "ana"))
            .isInstanceOf(com.plataformadecisao.controlplane.kiedmn.domain.exception.KieEngineNotFoundException.class);

        KieEngine kie = new KieEngine("k1", KEY, EngineType.APACHE_KIE_DMN, "DMN", "Desc", "https://pd.local/ns", "m", 1, 1L, NOW, NOW);
        when(kieEngineRepository.findByEngineKey(KEY)).thenReturn(Optional.of(kie));
        when(scenarioRepository.findEnabled("APACHE_KIE_DMN", "credito-pf")).thenReturn(List.of(s1));
        when(kieDraftRepository.findByEngineKey(KEY)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.runKie("credito-pf", "DRAFT", null, "ana"))
            .isInstanceOf(com.plataformadecisao.controlplane.kiedmn.domain.exception.KieDmnDraftNotFoundException.class);

        when(kieSnapshotReader.findByEngineKeyAndVersion(KEY, 9)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.runKie("credito-pf", "PUBLISHED", 9, "ana"))
            .isInstanceOf(com.plataformadecisao.controlplane.kiedmn.domain.exception.KieDmnPublishedSnapshotNotFoundException.class);

        when(kieSnapshotReader.findLatestByEngineKey(KEY)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.runKie("credito-pf", "PUBLISHED", null, "ana"))
            .isInstanceOf(com.plataformadecisao.controlplane.kiedmn.domain.exception.KieDmnPublishedSnapshotNotFoundException.class);
    }
}
