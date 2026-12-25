package com.plataformadecisao.controlplane.backtest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.plataformadecisao.controlplane.audit.application.service.AuditQueryService;
import com.plataformadecisao.controlplane.audit.domain.model.DecisionAuditEntry;
import com.plataformadecisao.controlplane.backtest.adapter.out.json.JacksonBacktestJsonCodecAdapter;
import com.plataformadecisao.controlplane.backtest.application.service.BacktestWorkerService;
import com.plataformadecisao.controlplane.backtest.domain.model.BacktestDivergenceRecord;
import com.plataformadecisao.controlplane.backtest.domain.model.BacktestJob;
import com.plataformadecisao.controlplane.backtest.domain.model.BacktestJob.BacktestSourceType;
import com.plataformadecisao.controlplane.backtest.domain.model.BacktestJob.BacktestStatus;
import com.plataformadecisao.controlplane.backtest.domain.port.out.BacktestRepositoryPort;
import com.plataformadecisao.controlplane.engine.domain.model.DecisionEngine;
import com.plataformadecisao.controlplane.engine.domain.port.out.EngineRepositoryPort;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnDraft;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnEvaluationResult;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnSnapshot;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieDmnDraftRepositoryPort;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieDmnEvaluatorPort;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieDmnEvaluatorPort.CompiledDmnHandle;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieDmnSnapshotRepositoryPort;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieEngineRepositoryPort;
import com.plataformadecisao.controlplane.publication.domain.model.RuleSnapshot;
import com.plataformadecisao.controlplane.publication.domain.port.out.RuleSnapshotRepositoryPort;
import com.plataformadecisao.controlplane.ruleset.domain.model.RuleDraft;
import com.plataformadecisao.controlplane.ruleset.domain.port.out.RuleDraftRepositoryPort;
import com.plataformadecisao.core.audit.AuditPolicy;
import com.plataformadecisao.core.audit.MaskingStrategy;
import com.plataformadecisao.core.backtest.BacktestImpactSummary;
import com.plataformadecisao.core.engine.EngineContract;
import com.plataformadecisao.core.engine.EngineKey;
import com.plataformadecisao.core.engine.FieldType;
import com.plataformadecisao.core.engine.InputFieldDefinition;
import com.plataformadecisao.core.engine.OutputFieldDefinition;
import com.plataformadecisao.core.evaluation.DecisionTableEvaluator;
import com.plataformadecisao.core.rule.ConditionOperator;
import com.plataformadecisao.core.rule.DecisionRule;
import com.plataformadecisao.core.rule.DecisionTableDefinition;
import com.plataformadecisao.core.rule.HitPolicy;
import com.plataformadecisao.core.rule.RuleCondition;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import tools.jackson.databind.json.JsonMapper;

class BacktestWorkerServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-25T12:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
    private static final EngineKey KEY = new EngineKey("credito");
    private static final EngineContract CONTRACT = new EngineContract(
        List.of(
            new InputFieldDefinition("score", FieldType.NUMBER, true, "Score"),
            new InputFieldDefinition("vip", FieldType.BOOLEAN, false, "VIP"),
            new InputFieldDefinition("cpf", FieldType.STRING, false, "CPF", true)
        ),
        List.of(new OutputFieldDefinition("decisao", FieldType.STRING, "Decisão"))
    );

    @TempDir
    Path tempDir;

    private static DecisionTableDefinition tableWithThreshold(int threshold) {
        return new DecisionTableDefinition(
            HitPolicy.FIRST,
            List.of(
                new DecisionRule("r1", 1, 10, "Aprova", true,
                    List.of(new RuleCondition("score", ConditionOperator.GREATER_OR_EQUAL, BigDecimal.valueOf(threshold))),
                    Map.of("decisao", "APROVADO")),
                new DecisionRule("fb", 2, 1, "Fallback", true, List.of(), Map.of("decisao", "NEGADO"))
            ),
            Map.of("decisao", "NEGADO")
        );
    }

    private BacktestWorkerService worker(
        BacktestRepositoryPort repo,
        EngineRepositoryPort engRepo,
        RuleDraftRepositoryPort draftRepo,
        RuleSnapshotRepositoryPort snapRepo,
        KieDmnDraftRepositoryPort kieDraftRepo,
        KieDmnSnapshotRepositoryPort kieSnapRepo,
        KieDmnEvaluatorPort kieEval,
        AuditQueryService auditQuery
    ) {
        return new BacktestWorkerService(
            repo, engRepo, draftRepo, snapRepo,
            mock(KieEngineRepositoryPort.class), kieDraftRepo, kieSnapRepo, kieEval,
            auditQuery, new DecisionTableEvaluator(),
            new JacksonBacktestJsonCodecAdapter(JsonMapper.builder().build()),
            CLOCK, 2, "salt-t", "worker-1"
        );
    }

    @Test
    void deveExecutarNativeCsvDraftComCoercaoMascaramentoEErroDeLinha() throws Exception {
        Path csv = tempDir.resolve("input.csv");
        Files.writeString(csv, "score,vip,cpf\n750,true,111\n680,false,222\ninvalido,nope,333\n", StandardCharsets.UTF_8);

        BacktestRepositoryPort repo = mock(BacktestRepositoryPort.class);
        EngineRepositoryPort engRepo = mock(EngineRepositoryPort.class);
        RuleDraftRepositoryPort draftRepo = mock(RuleDraftRepositoryPort.class);
        RuleSnapshotRepositoryPort snapRepo = mock(RuleSnapshotRepositoryPort.class);

        AuditPolicy ap = new AuditPolicy(true, 1.0, 90, MaskingStrategy.REDACT, List.of("cpf"));
        RuleSnapshot base = mock(RuleSnapshot.class);
        when(base.contractSnapshot()).thenReturn(CONTRACT);
        when(base.ruleDefinition()).thenReturn(tableWithThreshold(700));
        when(base.auditPolicy()).thenReturn(ap);

        RuleDraft draft = mock(RuleDraft.class);
        when(draft.ruleDefinition()).thenReturn(tableWithThreshold(650));

        DecisionEngine engine = mock(DecisionEngine.class);
        when(engine.contract()).thenReturn(CONTRACT);

        BacktestJob job = new BacktestJob(
            "j1", "NATIVE", "credito", "Estudo", BacktestStatus.RUNNING, BacktestSourceType.UPLOAD_CSV,
            1, "DRAFT", null, null, "decisao", csv.toString(), 3, 0, 0, 0, false, null, null, "alice", NOW, null, NOW
        );
        when(repo.claimNextQueued(eq("j1"), any(), eq("worker-1"))).thenReturn(Optional.of(job));
        when(snapRepo.findByEngineKeyAndVersion(KEY, 1)).thenReturn(Optional.of(base));
        when(draftRepo.findByEngineKey(KEY)).thenReturn(Optional.of(draft));
        when(engRepo.findByEngineKey(KEY)).thenReturn(Optional.of(engine));

        BacktestWorkerService svc = worker(repo, engRepo, draftRepo, snapRepo,
            mock(KieDmnDraftRepositoryPort.class), mock(KieDmnSnapshotRepositoryPort.class),
            mock(KieDmnEvaluatorPort.class), mock(AuditQueryService.class));
        svc.runJob("j1");

        ArgumentCaptor<BacktestImpactSummary> sumCap = ArgumentCaptor.forClass(BacktestImpactSummary.class);
        verify(repo).markCompleted(eq("j1"), eq(3L), eq(3L), eq(1L), eq(1L), sumCap.capture(), eq(NOW));
        assertThat(sumCap.getValue().changedRows()).isEqualTo(1);
        assertThat(sumCap.getValue().errorRows()).isEqualTo(1);
        assertThat(sumCap.getValue().unchangedRows()).isEqualTo(1);
        assertThat(sumCap.getValue().avgBaselineMs()).isGreaterThanOrEqualTo(0.0);
        assertThat(sumCap.getValue().avgCandidateMs()).isGreaterThanOrEqualTo(0.0);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<BacktestDivergenceRecord>> batchCap = ArgumentCaptor.forClass(List.class);
        verify(repo).saveResultsBatch(batchCap.capture());
        assertThat(batchCap.getValue()).hasSize(2);
        assertThat(batchCap.getValue().getFirst().rowIndex()).isEqualTo(2L);
        assertThat(batchCap.getValue().getFirst().inputMasked()).containsEntry("cpf", "***");
        assertThat(batchCap.getValue().get(1).rowIndex()).isEqualTo(3L);
        assertThat(batchCap.getValue().get(1).fromValue()).isEqualTo("ERROR");
        assertThat(Files.exists(csv)).isFalse();

        // CSV vazio e sem uploadPath + executeAsync
        Path emptyCsv = tempDir.resolve("empty.csv");
        Files.writeString(emptyCsv, "   \n", StandardCharsets.UTF_8);
        assertThat(BacktestWorkerService.parseCsv(emptyCsv)).isEmpty();
        Path missingHeaders = tempDir.resolve("short.csv");
        Files.writeString(missingHeaders, "a,b\n1\n", StandardCharsets.UTF_8);
        var expectedShort = new java.util.LinkedHashMap<String, Object>();
        expectedShort.put("a", "1");
        expectedShort.put("b", null);
        assertThat(BacktestWorkerService.parseCsv(missingHeaders)).containsExactly(expectedShort);

        // Construtor com claimOwner/maskingSalt nulos + executeAsync
        BacktestWorkerService asyncWorker = new BacktestWorkerService(
            repo, engRepo, draftRepo, snapRepo,
            mock(KieEngineRepositoryPort.class), mock(KieDmnDraftRepositoryPort.class),
            mock(KieDmnSnapshotRepositoryPort.class), mock(KieDmnEvaluatorPort.class),
            mock(AuditQueryService.class), new DecisionTableEvaluator(),
            new JacksonBacktestJsonCodecAdapter(JsonMapper.builder().build()),
            CLOCK, 1, null, null
        );
        when(repo.claimNextQueued(eq("async-1"), any(), eq("control-plane"))).thenReturn(Optional.empty());
        asyncWorker.executeAsync("async-1");
        verify(repo, org.mockito.Mockito.timeout(2000)).claimNextQueued(eq("async-1"), any(), eq("control-plane"));

        // Erros de lookup nativo (baseline, draft, candidata)
        when(snapRepo.findByEngineKeyAndVersion(KEY, 9)).thenReturn(Optional.empty());
        when(repo.claimNextQueued(eq("nb"), any(), eq("worker-1"))).thenReturn(Optional.of(
            new BacktestJob("nb", "NATIVE", "credito", "NB", BacktestStatus.RUNNING, BacktestSourceType.UPLOAD_CSV,
                9, "DRAFT", null, null, "decisao", null, 0, 0, 0, 0, false, null, null, "alice", NOW, null, NOW)
        ));
        svc.runJob("nb");
        verify(repo).markFailed(eq("nb"), eq("Baseline v9 não encontrada."), eq(NOW));

        when(draftRepo.findByEngineKey(KEY)).thenReturn(Optional.empty());
        when(repo.claimNextQueued(eq("nd"), any(), eq("worker-1"))).thenReturn(Optional.of(
            new BacktestJob("nd", "NATIVE", "credito", "ND", BacktestStatus.RUNNING, BacktestSourceType.UPLOAD_CSV,
                1, "DRAFT", null, null, "decisao", null, 0, 0, 0, 0, false, null, null, "alice", NOW, null, NOW)
        ));
        svc.runJob("nd");
        verify(repo).markFailed(eq("nd"), eq("Rascunho ativo não encontrado."), eq(NOW));

        when(snapRepo.findByEngineKeyAndVersion(KEY, 8)).thenReturn(Optional.empty());
        when(repo.claimNextQueued(eq("nc"), any(), eq("worker-1"))).thenReturn(Optional.of(
            new BacktestJob("nc", "NATIVE", "credito", "NC", BacktestStatus.RUNNING, BacktestSourceType.UPLOAD_CSV,
                1, "PUBLISHED", 8, null, "decisao", null, 0, 0, 0, 0, false, null, null, "alice", NOW, null, NOW)
        ));
        svc.runJob("nc");
        verify(repo).markFailed(eq("nc"), eq("Candidata v8 não encontrada."), eq(NOW));
    }

    @Test
    void deveExecutarNativePublishedJsonECancelarEntreLotes() throws Exception {
        Path jsonFile = tempDir.resolve("rows.json");
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < 502; i++) {
            if (i > 0) sb.append(',');
            sb.append("{\"score\":680,\"cpf\":\"111\"}");
        }
        sb.append(']');
        Files.writeString(jsonFile, sb.toString(), StandardCharsets.UTF_8);

        BacktestRepositoryPort repo = mock(BacktestRepositoryPort.class);
        RuleSnapshotRepositoryPort snapRepo = mock(RuleSnapshotRepositoryPort.class);
        RuleSnapshot base = mock(RuleSnapshot.class);
        when(base.contractSnapshot()).thenReturn(CONTRACT);
        when(base.ruleDefinition()).thenReturn(tableWithThreshold(700));
        when(base.auditPolicy()).thenReturn(AuditPolicy.DEFAULT);
        RuleSnapshot cand = mock(RuleSnapshot.class);
        when(cand.contractSnapshot()).thenReturn(CONTRACT);
        when(cand.ruleDefinition()).thenReturn(tableWithThreshold(650));

        BacktestJob job = new BacktestJob(
            "j2", "NATIVE", "credito", "Lote grande", BacktestStatus.RUNNING, BacktestSourceType.UPLOAD_JSON,
            1, "PUBLISHED", 2, null, "decisao", jsonFile.toString(), 502, 0, 0, 0, false, null, null, "alice", NOW, null, NOW
        );
        when(repo.claimNextQueued(eq("j2"), any(), eq("worker-1"))).thenReturn(Optional.of(job));
        when(snapRepo.findByEngineKeyAndVersion(KEY, 1)).thenReturn(Optional.of(base));
        when(snapRepo.findByEngineKeyAndVersion(KEY, 2)).thenReturn(Optional.of(cand));
        when(repo.isCancelRequested("j2")).thenReturn(true);

        BacktestWorkerService svc = worker(repo, mock(EngineRepositoryPort.class), mock(RuleDraftRepositoryPort.class),
            snapRepo, mock(KieDmnDraftRepositoryPort.class), mock(KieDmnSnapshotRepositoryPort.class),
            mock(KieDmnEvaluatorPort.class), mock(AuditQueryService.class));
        svc.runJob("j2");

        verify(repo).updateProgress("j2", 500L, 500L, 0L);
        verify(repo).markCancelled("j2", 500L, 500L, 0L, NOW);
        verify(repo, never()).markCompleted(any(), anyLong(), anyLong(), anyLong(), anyLong(), any(), any());
    }

    @Test
    void deveExecutarKieAuditSampleETratarErrosEClaimVazio() {
        BacktestRepositoryPort repo = mock(BacktestRepositoryPort.class);
        KieDmnSnapshotRepositoryPort kieSnapRepo = mock(KieDmnSnapshotRepositoryPort.class);
        KieDmnDraftRepositoryPort kieDraftRepo = mock(KieDmnDraftRepositoryPort.class);
        KieDmnEvaluatorPort kieEval = mock(KieDmnEvaluatorPort.class);
        AuditQueryService auditQuery = mock(AuditQueryService.class);

        KieDmnSnapshot base = mock(KieDmnSnapshot.class);
        when(base.dmnXml()).thenReturn("<base/>");
        when(base.auditPolicy()).thenReturn(new AuditPolicy(true, 1.0, 90, MaskingStrategy.REDACT, List.of("cpf")));
        KieDmnDraft draft = mock(KieDmnDraft.class);
        when(draft.dmnXml()).thenReturn("<draft/>");

        CompiledDmnHandle hBase = mock(CompiledDmnHandle.class);
        CompiledDmnHandle hCand = mock(CompiledDmnHandle.class);
        when(kieEval.compile("<base/>")).thenReturn(hBase);
        when(kieEval.compile("<draft/>")).thenReturn(hCand);
        when(hBase.evaluate(any(), eq(List.of())))
            .thenReturn(new KieDmnEvaluationResult("ns", "m", List.of(), Map.of("decisao", "NEGADO"), List.of(), false, 1000L))
            .thenThrow(new IllegalStateException("feel error"));
        when(hCand.evaluate(any(), eq(List.of())))
            .thenReturn(new KieDmnEvaluationResult("ns", "m", List.of(), Map.of("decisao", "APROVADO"), List.of(), false, 1200L));

        when(auditQuery.findRecentSamples("APACHE_KIE_DMN", "credito", 2)).thenReturn(List.of(
            new DecisionAuditEntry("d1", "c1", "APACHE_KIE_DMN", "credito", 1, "CHAMPION", "p1", true, null, false, 1.0, Map.of("cpf", "123"), Map.of(), List.of(), NOW, NOW),
            new DecisionAuditEntry("d2", "c2", "APACHE_KIE_DMN", "credito", 1, "CHAMPION", "p1", true, null, false, 1.0, Map.of("cpf", "456"), Map.of(), List.of(), NOW, NOW)
        ));

        BacktestJob job = new BacktestJob(
            "jk", "APACHE_KIE_DMN", "credito", "KIE", BacktestStatus.RUNNING, BacktestSourceType.AUDIT_SAMPLE,
            1, "DRAFT", null, null, "decisao", null, 2, 0, 0, 0, false, null, null, "alice", NOW, null, NOW
        );
        when(repo.claimNextQueued(eq("jk"), any(), eq("worker-1"))).thenReturn(Optional.of(job));
        when(kieSnapRepo.findByEngineKeyAndVersion(KEY, 1)).thenReturn(Optional.of(base));
        when(kieDraftRepo.findByEngineKey(KEY)).thenReturn(Optional.of(draft));

        BacktestWorkerService svc = worker(repo, mock(EngineRepositoryPort.class), mock(RuleDraftRepositoryPort.class),
            mock(RuleSnapshotRepositoryPort.class), kieDraftRepo, kieSnapRepo, kieEval, auditQuery);
        svc.runJob("jk");

        verify(repo).markCompleted(eq("jk"), eq(2L), eq(2L), eq(1L), eq(1L), any(), eq(NOW));
        verify(repo, atLeastOnce()).saveResultsBatch(any());

        // claim vazio não faz nada
        when(repo.claimNextQueued(eq("empty"), any(), eq("worker-1"))).thenReturn(Optional.empty());
        svc.runJob("empty");

        // exceção marca FAILED
        when(repo.claimNextQueued(eq("fail"), any(), eq("worker-1"))).thenReturn(Optional.of(
            new BacktestJob("fail", "NATIVE", "credito", "F", BacktestStatus.RUNNING, BacktestSourceType.UPLOAD_CSV,
                1, "DRAFT", null, null, "decisao", null, 0, 0, 0, 0, false, null, null, "alice", NOW, null, NOW)
        ));
        svc.runJob("fail");
        verify(repo).markFailed(eq("fail"), any(), eq(NOW));

        // KIE baseline, draft e PUBLISHED sem snapshot falham de forma controlada
        when(repo.claimNextQueued(eq("kb"), any(), eq("worker-1"))).thenReturn(Optional.of(
            new BacktestJob("kb", "APACHE_KIE_DMN", "credito", "KB", BacktestStatus.RUNNING, BacktestSourceType.UPLOAD_CSV,
                99, "DRAFT", null, null, "decisao", null, 0, 0, 0, 0, false, null, null, "alice", NOW, null, NOW)
        ));
        when(kieSnapRepo.findByEngineKeyAndVersion(KEY, 99)).thenReturn(Optional.empty());
        svc.runJob("kb");
        verify(repo).markFailed(eq("kb"), eq("Baseline DMN v99 não encontrada."), eq(NOW));

        when(repo.claimNextQueued(eq("kd"), any(), eq("worker-1"))).thenReturn(Optional.of(
            new BacktestJob("kd", "APACHE_KIE_DMN", "credito", "KD", BacktestStatus.RUNNING, BacktestSourceType.UPLOAD_CSV,
                1, "DRAFT", null, null, "decisao", null, 0, 0, 0, 0, false, null, null, "alice", NOW, null, NOW)
        ));
        when(kieDraftRepo.findByEngineKey(KEY)).thenReturn(Optional.empty());
        svc.runJob("kd");
        verify(repo).markFailed(eq("kd"), eq("Rascunho DMN ativo não encontrado."), eq(NOW));

        when(repo.claimNextQueued(eq("kp"), any(), eq("worker-1"))).thenReturn(Optional.of(
            new BacktestJob("kp", "APACHE_KIE_DMN", "credito", "KP", BacktestStatus.RUNNING, BacktestSourceType.UPLOAD_CSV,
                1, "PUBLISHED", 99, null, "decisao", null, 0, 0, 0, 0, false, null, null, "alice", NOW, null, NOW)
        ));
        svc.runJob("kp");
        verify(repo).markFailed(eq("kp"), eq("Candidata DMN v99 não encontrada."), eq(NOW));
    }

    @Test
    void deveExecutarKiePublishedComCancelamentoEntreLotes() throws Exception {
        Path jsonFile = tempDir.resolve("kie-rows.json");
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < 501; i++) {
            if (i > 0) sb.append(',');
            sb.append("{\"score\":700}");
        }
        sb.append(']');
        Files.writeString(jsonFile, sb.toString(), StandardCharsets.UTF_8);

        BacktestRepositoryPort repo = mock(BacktestRepositoryPort.class);
        KieDmnSnapshotRepositoryPort kieSnapRepo = mock(KieDmnSnapshotRepositoryPort.class);
        KieDmnEvaluatorPort kieEval = mock(KieDmnEvaluatorPort.class);
        KieDmnSnapshot s1 = mock(KieDmnSnapshot.class);
        KieDmnSnapshot s2 = mock(KieDmnSnapshot.class);
        when(s1.dmnXml()).thenReturn("<v1/>");
        when(s1.auditPolicy()).thenReturn(AuditPolicy.DEFAULT);
        when(s2.dmnXml()).thenReturn("<v2/>");
        CompiledDmnHandle h = mock(CompiledDmnHandle.class);
        when(kieEval.compile(any())).thenReturn(h);
        when(h.evaluate(any(), eq(List.of()))).thenReturn(
            new KieDmnEvaluationResult("ns", "m", List.of(), Map.of("decisao", "OK"), List.of(), false, 500L)
        );

        BacktestJob job = new BacktestJob(
            "kc", "APACHE_KIE_DMN", "credito", "KC", BacktestStatus.RUNNING, BacktestSourceType.UPLOAD_JSON,
            1, "PUBLISHED", 2, null, "decisao", jsonFile.toString(), 501, 0, 0, 0, false, null, null, "alice", NOW, null, NOW
        );
        when(repo.claimNextQueued(eq("kc"), any(), eq("worker-1"))).thenReturn(Optional.of(job));
        when(kieSnapRepo.findByEngineKeyAndVersion(KEY, 1)).thenReturn(Optional.of(s1));
        when(kieSnapRepo.findByEngineKeyAndVersion(KEY, 2)).thenReturn(Optional.of(s2));
        when(repo.isCancelRequested("kc")).thenReturn(true);

        BacktestWorkerService svc = worker(repo, mock(EngineRepositoryPort.class), mock(RuleDraftRepositoryPort.class),
            mock(RuleSnapshotRepositoryPort.class), mock(KieDmnDraftRepositoryPort.class), kieSnapRepo, kieEval, mock(AuditQueryService.class));
        svc.runJob("kc");
        verify(repo).markCancelled("kc", 500L, 0L, 0L, NOW);
    }
}
