package com.plataformadecisao.controlplane.analysis.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.plataformadecisao.controlplane.analysis.domain.exception.StaticAnalysisBlockedException;
import com.plataformadecisao.controlplane.analysis.domain.port.out.KieDmnStaticAnalyzerPort;
import com.plataformadecisao.controlplane.analysis.domain.port.out.StaticAnalysisMetricsPort;
import com.plataformadecisao.controlplane.engine.domain.exception.EngineNotFoundException;
import com.plataformadecisao.controlplane.engine.domain.model.DecisionEngine;
import com.plataformadecisao.controlplane.engine.domain.model.EnginePolicies;
import com.plataformadecisao.controlplane.engine.domain.model.EnginePolicies.GovernancePolicy;
import com.plataformadecisao.controlplane.engine.domain.model.EnginePolicies.RegressionGatePolicy;
import com.plataformadecisao.controlplane.engine.domain.model.EnginePolicies.StaticAnalysisPolicy;
import com.plataformadecisao.controlplane.engine.domain.port.out.EngineRepositoryPort;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieDmnDraftNotFoundException;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieEngineNotFoundException;
import com.plataformadecisao.controlplane.kiedmn.domain.model.EngineType;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnDraft;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnModelSummary;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieEngine;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieDmnDraftRepositoryPort;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieEngineRepositoryPort;
import com.plataformadecisao.controlplane.ruleset.domain.exception.RuleDraftNotFoundException;
import com.plataformadecisao.controlplane.ruleset.domain.model.RuleDraft;
import com.plataformadecisao.controlplane.ruleset.domain.port.out.RuleDraftRepositoryPort;
import com.plataformadecisao.core.analysis.AnalysisFindingType;
import com.plataformadecisao.core.analysis.AnalysisSeverity;
import com.plataformadecisao.core.analysis.RuleAnalysisFinding;
import com.plataformadecisao.core.analysis.StaticAnalysisReport;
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

class StaticAnalysisServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-24T12:00:00Z");
    private static final EngineKey KEY = new EngineKey("credito-pf");
    private static final EngineContract CONTRACT = new EngineContract(
        List.of(new InputFieldDefinition("score", FieldType.NUMBER, true, "Score")),
        List.of(new OutputFieldDefinition("decisao", FieldType.STRING, "Decisão"))
    );

    private EngineRepositoryPort engineRepository;
    private RuleDraftRepositoryPort draftRepository;
    private KieEngineRepositoryPort kieEngineRepository;
    private KieDmnDraftRepositoryPort kieDraftRepository;
    private KieDmnStaticAnalyzerPort kieStaticAnalyzer;
    private StaticAnalysisMetricsPort metricsPort;
    private StaticAnalysisService service;

    @BeforeEach
    void setUp() {
        engineRepository = mock(EngineRepositoryPort.class);
        draftRepository = mock(RuleDraftRepositoryPort.class);
        kieEngineRepository = mock(KieEngineRepositoryPort.class);
        kieDraftRepository = mock(KieDmnDraftRepositoryPort.class);
        kieStaticAnalyzer = mock(KieDmnStaticAnalyzerPort.class);
        metricsPort = mock(StaticAnalysisMetricsPort.class);
        service = new StaticAnalysisService(
            engineRepository, draftRepository, kieEngineRepository, kieDraftRepository,
            kieStaticAnalyzer, metricsPort, Clock.fixed(NOW, ZoneOffset.UTC)
        );
    }

    private DecisionEngine engine(boolean blockOnErrors) {
        return new DecisionEngine(
            "e1", KEY, "Crédito PF", "Desc", CONTRACT,
            null, 0L, NOW, NOW,
            new EnginePolicies(
                new StaticAnalysisPolicy(blockOnErrors),
                new RegressionGatePolicy(false),
                new GovernancePolicy(false)
            )
        );
    }

    private DecisionTableDefinition overlappingTable() {
        return new DecisionTableDefinition(
            HitPolicy.FIRST,
            List.of(
                new DecisionRule("r1", 1, 10, "Aprova", true,
                    List.of(new RuleCondition("score", ConditionOperator.GREATER_OR_EQUAL, new BigDecimal("700"))),
                    Map.of("decisao", "APROVADO")),
                new DecisionRule("r2", 2, 10, "Reprova conflito", true,
                    List.of(new RuleCondition("score", ConditionOperator.GREATER_OR_EQUAL, new BigDecimal("700"))),
                    Map.of("decisao", "REPROVADO"))
            ),
            Map.of("decisao", "ANALISE")
        );
    }

    private DecisionTableDefinition cleanTable() {
        return new DecisionTableDefinition(
            HitPolicy.FIRST,
            List.of(
                new DecisionRule("r1", 1, 10, "Aprova", true,
                    List.of(new RuleCondition("score", ConditionOperator.GREATER_OR_EQUAL, new BigDecimal("700"))),
                    Map.of("decisao", "APROVADO")),
                new DecisionRule("fb", 2, 1, "Fallback", true, List.of(), Map.of("decisao", "REPROVADO"))
            ),
            Map.of("decisao", "REPROVADO")
        );
    }

    @Test
    @DisplayName("Deve analisar rascunho nativo salvo e registrar métricas")
    void deveAnalisarRascunhoNativoSalvo() {
        when(engineRepository.findByEngineKey(KEY)).thenReturn(Optional.of(engine(false)));
        RuleDraft draft = new RuleDraft("d1", KEY, cleanTable(), null, 3L, "ana", NOW, NOW);
        when(draftRepository.findByEngineKey(KEY)).thenReturn(Optional.of(draft));

        StaticAnalysisReport report = service.analyzeNativeDraft("credito-pf", null);

        assertThat(report.draftVersion()).isEqualTo(3);
        assertThat(report.errorCount()).isZero();
        verify(metricsPort).recordAnalysis(eq(report), anyLong());
    }

    @Test
    @DisplayName("Deve analisar override de tabela nativa sem exigir rascunho salvo")
    void deveAnalisarOverrideNativo() {
        when(engineRepository.findByEngineKey(KEY)).thenReturn(Optional.of(engine(false)));
        when(draftRepository.findByEngineKey(KEY)).thenReturn(Optional.empty());

        StaticAnalysisReport report = service.analyzeNativeDraft("credito-pf", overlappingTable());

        assertThat(report.hasErrors()).isTrue();
        assertThat(report.draftVersion()).isNull();
    }

    @Test
    @DisplayName("Deve lançar 404 quando motor ou rascunho nativo não existe")
    void deveLancar404Nativo() {
        when(engineRepository.findByEngineKey(KEY)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.analyzeNativeDraft("credito-pf", null))
            .isInstanceOf(EngineNotFoundException.class);

        when(engineRepository.findByEngineKey(KEY)).thenReturn(Optional.of(engine(false)));
        when(draftRepository.findByEngineKey(KEY)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.analyzeNativeDraft("credito-pf", null))
            .isInstanceOf(RuleDraftNotFoundException.class);
    }

    @Test
    @DisplayName("Deve bloquear publicação nativa quando blockOnErrors=true e há erros")
    void deveBloquearPublicacaoNativaComErro() {
        DecisionEngine strict = engine(true);
        assertThatThrownBy(() -> service.analyzeAndEnforceNative(strict, overlappingTable(), 2))
            .isInstanceOf(StaticAnalysisBlockedException.class)
            .hasMessageContaining("credito-pf")
            .satisfies(ex -> {
                StaticAnalysisBlockedException blk = (StaticAnalysisBlockedException) ex;
                assertThat(blk.getFindings()).isNotEmpty()
                    .allMatch(f -> f.severity() == AnalysisSeverity.ERROR);
            });

        DecisionEngine permissive = engine(false);
        StaticAnalysisReport allowed = service.analyzeAndEnforceNative(permissive, overlappingTable(), 2);
        assertThat(allowed.hasErrors()).isTrue();

        when(engineRepository.findByEngineKey(KEY)).thenReturn(Optional.of(permissive));
        RuleDraft existing = new RuleDraft("d1", KEY, cleanTable(), null, 7L, "ana", NOW, NOW);
        when(draftRepository.findByEngineKey(KEY)).thenReturn(Optional.of(existing));
        StaticAnalysisReport overrideWithDraft = service.analyzeNativeDraft("credito-pf", overlappingTable());
        assertThat(overrideWithDraft.draftVersion()).isEqualTo(7);
        verify(metricsPort).recordAnalysis(eq(overrideWithDraft), anyLong());
    }

    @Test
    @DisplayName("Deve analisar e aplicar gate em motor KIE DMN")
    void deveAnalisarEEnforceKie() {
        KieEngine kie = new KieEngine("k1", KEY, EngineType.APACHE_KIE_DMN, "DMN", "Desc", "https://pd.local/ns", "model",
            null, 0L, NOW, NOW);
        when(kieEngineRepository.findByEngineKey(KEY)).thenReturn(Optional.of(kie));
        when(kieDraftRepository.findByEngineKey(KEY)).thenReturn(Optional.of(
            new KieDmnDraft("kd1", KEY, "<definitions/>", new KieDmnModelSummary("https://pd.local/ns", "m", List.of(), List.of()), 14, null, 4L, "ana", NOW, NOW)
        ));
        StaticAnalysisReport reportWithError = StaticAnalysisReport.of(
            "APACHE_KIE_DMN", 4, NOW,
            List.of(
                new RuleAnalysisFinding(AnalysisFindingType.OVERLAP, AnalysisSeverity.ERROR, "d1", "x", "erro", "corrigir"),
                new RuleAnalysisFinding(AnalysisFindingType.GAP, AnalysisSeverity.WARNING, "d1", "x", "aviso", "cobrir")
            ),
            List.of()
        );
        when(kieStaticAnalyzer.analyze(any(), any(), eq(NOW))).thenReturn(reportWithError);

        StaticAnalysisReport r1 = service.analyzeKieDraft("credito-pf", null);
        assertThat(r1.hasErrors()).isTrue();
        assertThat(r1.draftVersion()).isEqualTo(4);
        verify(metricsPort).recordAnalysis(eq(r1), anyLong());
        StaticAnalysisReport r2 = service.analyzeKieDraft("credito-pf", "<definitions name=\"override\"/>");
        assertThat(r2.draftVersion()).isEqualTo(4);
        when(kieDraftRepository.findByEngineKey(KEY)).thenReturn(Optional.empty());
        StaticAnalysisReport r3 = service.analyzeKieDraft("credito-pf", "<definitions name=\"override\"/>");
        assertThat(r3.errorCount()).isEqualTo(1);
        assertThat(r3.warningCount()).isEqualTo(1);

        assertThatThrownBy(() -> service.analyzeAndEnforceKie("credito-pf", true, "<definitions/>", 4))
            .isInstanceOf(StaticAnalysisBlockedException.class)
            .satisfies(ex -> {
                StaticAnalysisBlockedException blk = (StaticAnalysisBlockedException) ex;
                assertThat(blk.getFindings()).hasSize(1);
                assertThat(blk.getFindings().getFirst().severity()).isEqualTo(AnalysisSeverity.ERROR);
            });
        assertThat(service.analyzeAndEnforceKie("credito-pf", false, "<definitions/>", 4).hasErrors()).isTrue();

        when(kieDraftRepository.findByEngineKey(KEY)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.analyzeKieDraft("credito-pf", null))
            .isInstanceOf(KieDmnDraftNotFoundException.class);

        when(kieEngineRepository.findByEngineKey(KEY)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.analyzeKieDraft("credito-pf", null))
            .isInstanceOf(KieEngineNotFoundException.class);
    }
}
