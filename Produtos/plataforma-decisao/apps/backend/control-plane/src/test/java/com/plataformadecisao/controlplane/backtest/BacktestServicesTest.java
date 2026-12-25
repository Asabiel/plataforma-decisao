package com.plataformadecisao.controlplane.backtest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.plataformadecisao.controlplane.backtest.adapter.out.json.JacksonBacktestJsonCodecAdapter;
import com.plataformadecisao.controlplane.backtest.application.service.BacktestJobService;
import com.plataformadecisao.controlplane.backtest.application.service.BacktestJobService.SubmitBacktestCommand;
import com.plataformadecisao.controlplane.backtest.application.service.BacktestWorkerService;
import com.plataformadecisao.controlplane.backtest.domain.exception.BacktestExceptions.BacktestFileTooLargeException;
import com.plataformadecisao.controlplane.backtest.domain.exception.BacktestExceptions.BacktestInvalidStateException;
import com.plataformadecisao.controlplane.backtest.domain.exception.BacktestExceptions.BacktestNotFoundException;
import com.plataformadecisao.controlplane.backtest.domain.exception.BacktestExceptions.BacktestRowLimitExceededException;
import com.plataformadecisao.controlplane.backtest.domain.exception.BacktestExceptions.InvalidBacktestConfigException;
import com.plataformadecisao.controlplane.backtest.domain.model.BacktestJob;
import com.plataformadecisao.controlplane.backtest.domain.model.BacktestJob.BacktestSourceType;
import com.plataformadecisao.controlplane.backtest.domain.model.BacktestJob.BacktestStatus;
import com.plataformadecisao.controlplane.backtest.domain.port.out.BacktestRepositoryPort;
import com.plataformadecisao.controlplane.engine.domain.exception.EngineNotFoundException;
import com.plataformadecisao.controlplane.engine.domain.port.out.EngineRepositoryPort;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieDmnDraftNotFoundException;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieDmnPublishedSnapshotNotFoundException;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieEngineNotFoundException;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnDraft;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnSnapshot;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieDmnDraftRepositoryPort;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieDmnSnapshotRepositoryPort;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieEngineRepositoryPort;
import com.plataformadecisao.controlplane.publication.domain.model.RuleSnapshot;
import com.plataformadecisao.controlplane.publication.domain.port.out.RuleSnapshotRepositoryPort;
import com.plataformadecisao.controlplane.ruleset.domain.exception.RuleDraftNotFoundException;
import com.plataformadecisao.controlplane.ruleset.domain.model.RuleDraft;
import com.plataformadecisao.controlplane.ruleset.domain.port.out.RuleDraftRepositoryPort;
import com.plataformadecisao.controlplane.sandbox.domain.exception.PublishedSnapshotNotFoundException;
import com.plataformadecisao.core.backtest.BacktestImpactSummary;
import com.plataformadecisao.core.backtest.TransitionMatrixEntry;
import com.plataformadecisao.core.engine.EngineKey;
import java.io.ByteArrayInputStream;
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
import tools.jackson.databind.json.JsonMapper;

class BacktestServicesTest {

    private static final Instant NOW = Instant.parse("2026-12-25T12:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    @TempDir
    Path tempDir;

    private BacktestJobService newSvc(
        BacktestRepositoryPort repo, BacktestWorkerService worker,
        EngineRepositoryPort engRepo, RuleDraftRepositoryPort draftRepo, RuleSnapshotRepositoryPort snapRepo,
        KieEngineRepositoryPort kieEngRepo, KieDmnDraftRepositoryPort kieDraftRepo, KieDmnSnapshotRepositoryPort kieSnapRepo
    ) {
        return new BacktestJobService(
            repo, worker, engRepo, draftRepo, snapRepo, kieEngRepo, kieDraftRepo, kieSnapRepo,
            new JacksonBacktestJsonCodecAdapter(JsonMapper.builder().build()), CLOCK, 100L, 2, 30L, tempDir
        );
    }

    @Test
    void deveValidarLimitesDeTamanhoLinhasEExportarCsvJsonSanitizado() {
        BacktestRepositoryPort repo = mock(BacktestRepositoryPort.class);
        BacktestWorkerService worker = mock(BacktestWorkerService.class);
        EngineRepositoryPort engRepo = mock(EngineRepositoryPort.class);
        RuleDraftRepositoryPort draftRepo = mock(RuleDraftRepositoryPort.class);
        RuleSnapshotRepositoryPort snapRepo = mock(RuleSnapshotRepositoryPort.class);
        BacktestJobService svc = newSvc(
            repo, worker, engRepo, draftRepo, snapRepo,
            mock(KieEngineRepositoryPort.class), mock(KieDmnDraftRepositoryPort.class), mock(KieDmnSnapshotRepositoryPort.class)
        );

        EngineKey key = new EngineKey("credito");
        when(engRepo.existsByEngineKey(key)).thenReturn(true);
        when(snapRepo.findByEngineKeyAndVersion(key, 1)).thenReturn(Optional.of(mock(RuleSnapshot.class)));
        when(snapRepo.findByEngineKeyAndVersion(key, 2)).thenReturn(Optional.of(mock(RuleSnapshot.class)));
        when(draftRepo.findByEngineKey(key)).thenReturn(Optional.of(mock(RuleDraft.class)));
        when(repo.insert(any())).thenAnswer(inv -> inv.getArgument(0));

        SubmitBacktestCommand cmd = new SubmitBacktestCommand("NATIVE", "credito", "Simulação", 1, "DRAFT", null, "decisao", BacktestSourceType.UPLOAD_CSV, null);
        // Excede bytes e exatamente igual ao limite (100 bytes)
        byte[] tooBig = new byte[150];
        assertThatThrownBy(() -> svc.submit(cmd, new ByteArrayInputStream(tooBig), "alice"))
            .isInstanceOf(BacktestFileTooLargeException.class);
        byte[] exact100 = ("s\n" + "1".repeat(97) + "\n").getBytes(StandardCharsets.UTF_8);
        assertThat(exact100).hasSize(100);
        assertThat(svc.submit(cmd, new ByteArrayInputStream(exact100), "alice").totalRows()).isEqualTo(1);
        // Excede linhas CSV
        String tooManyRows = "score\n700\n600\n500\n";
        assertThatThrownBy(() -> svc.submit(cmd, new ByteArrayInputStream(tooManyRows.getBytes(StandardCharsets.UTF_8)), "alice"))
            .isInstanceOf(BacktestRowLimitExceededException.class);
        // CSV válido
        String validCsv = "score\n700\n600\n";
        BacktestJob created = svc.submit(cmd, new ByteArrayInputStream(validCsv.getBytes(StandardCharsets.UTF_8)), "alice");
        assertThat(created.status()).isEqualTo(BacktestStatus.QUEUED);
        assertThat(created.totalRows()).isEqualTo(2);
        verify(worker).executeAsync(created.id());

        // UPLOAD_JSON válido e excedendo linhas
        SubmitBacktestCommand jsonCmd = new SubmitBacktestCommand("NATIVE", "credito", "JSON", 1, "PUBLISHED", 2, "decisao", BacktestSourceType.UPLOAD_JSON, null);
        assertThatThrownBy(() -> svc.submit(jsonCmd, new ByteArrayInputStream("[{\"a\":1},{\"a\":2},{\"a\":3}]".getBytes(StandardCharsets.UTF_8)), "alice"))
            .isInstanceOf(BacktestRowLimitExceededException.class);
        BacktestJob jsonJob = svc.submit(jsonCmd, new ByteArrayInputStream("[{\"a\":1},{\"a\":2}]".getBytes(StandardCharsets.UTF_8)), "alice");
        assertThat(jsonJob.candidateVersion()).isEqualTo(2);
        assertThat(jsonJob.totalRows()).isEqualTo(2);

        // AUDIT_SAMPLE válido, default (null -> 1000 excede maxRows=2) e excedendo limite
        SubmitBacktestCommand auditCmd = new SubmitBacktestCommand("NATIVE", "credito", "Audit", 1, "DRAFT", null, "decisao", BacktestSourceType.AUDIT_SAMPLE, 2);
        assertThat(svc.submit(auditCmd, null, "alice").totalRows()).isEqualTo(2);
        assertThatThrownBy(() -> svc.submit(new SubmitBacktestCommand("NATIVE", "credito", "Audit", 1, "DRAFT", null, "decisao", BacktestSourceType.AUDIT_SAMPLE, null), null, "alice"))
            .isInstanceOf(BacktestRowLimitExceededException.class);
        assertThatThrownBy(() -> svc.submit(new SubmitBacktestCommand("NATIVE", "credito", "Audit", 1, "DRAFT", null, "decisao", BacktestSourceType.AUDIT_SAMPLE, 3), null, "alice"))
            .isInstanceOf(BacktestRowLimitExceededException.class);
        assertThatThrownBy(() -> svc.submit(new SubmitBacktestCommand("NATIVE", "credito", "Audit", 1, "DRAFT", null, "decisao", BacktestSourceType.AUDIT_SAMPLE, 0), null, "alice"))
            .isInstanceOf(BacktestRowLimitExceededException.class);
        // candidateTarget null -> DRAFT, sourceType null -> UPLOAD_CSV
        assertThat(svc.submit(new SubmitBacktestCommand("NATIVE", "credito", "Dft", 1, null, null, "decisao", null, null),
            new ByteArrayInputStream("score\n1\n".getBytes(StandardCharsets.UTF_8)), "alice").candidateTarget()).isEqualTo("DRAFT");
        // listDivergences com contagem > 0 e validações de getDetail/cancel
        BacktestImpactSummary summary = new BacktestImpactSummary(
            2, 1, 1, 50.0, 0, Map.of("=EVIL", 1L), Map.of("SAFE", 1L),
            List.of(new TransitionMatrixEntry("=EVIL", "SAFE", 1)), 1.0, 1.0, 1.2, 1.2
        );
        BacktestJob completed = new BacktestJob(
            "job-1", "NATIVE", "credito", "Teste", BacktestStatus.COMPLETED, BacktestSourceType.UPLOAD_CSV,
            1, "DRAFT", null, null, "decisao", null, 2, 2, 1, 0, false, summary, null, "alice", NOW, NOW, NOW
        );
        when(repo.findById("job-1")).thenReturn(Optional.of(completed));
        when(repo.countResults("job-1", "A", "B")).thenReturn(1L);
        assertThat(svc.listDivergences("NATIVE", "credito", "job-1", "A", "B", -1, 500).totalPages()).isEqualTo(1);
        // cancel/getDetail para FAILED e CANCELLED e ausente
        when(repo.findById("job-f")).thenReturn(Optional.of(new BacktestJob(
            "job-f", "NATIVE", "credito", "F", BacktestStatus.FAILED, BacktestSourceType.UPLOAD_CSV,
            1, "DRAFT", null, null, "decisao", null, 1, 0, 0, 0, false, null, null, "alice", NOW, NOW, NOW
        )));
        when(repo.findById("job-c")).thenReturn(Optional.of(new BacktestJob(
            "job-c", "NATIVE", "credito", "C", BacktestStatus.CANCELLED, BacktestSourceType.UPLOAD_CSV,
            1, "DRAFT", null, null, "decisao", null, 1, 0, 0, 0, false, null, null, "alice", NOW, NOW, NOW
        )));
        assertThatThrownBy(() -> svc.cancel("NATIVE", "credito", "job-f")).isInstanceOf(BacktestInvalidStateException.class);
        assertThatThrownBy(() -> svc.cancel("NATIVE", "credito", "job-c")).isInstanceOf(BacktestInvalidStateException.class);
        assertThatThrownBy(() -> svc.getDetail("NATIVE", "credito", "missing")).isInstanceOf(BacktestNotFoundException.class);

        // Validações de configuração
        assertThatThrownBy(() -> svc.submit(new SubmitBacktestCommand("NATIVE", "credito", " ", 1, "DRAFT", null, "decisao", BacktestSourceType.UPLOAD_CSV, null), null, "a"))
            .isInstanceOf(InvalidBacktestConfigException.class);
        assertThatThrownBy(() -> svc.submit(new SubmitBacktestCommand("NATIVE", "credito", "Ok", 1, "DRAFT", null, " ", BacktestSourceType.UPLOAD_CSV, null), null, "a"))
            .isInstanceOf(InvalidBacktestConfigException.class);
        assertThatThrownBy(() -> svc.submit(new SubmitBacktestCommand("NATIVE", "credito", "Ok", 0, "DRAFT", null, "decisao", BacktestSourceType.UPLOAD_CSV, null), null, "a"))
            .isInstanceOf(InvalidBacktestConfigException.class);
        assertThatThrownBy(() -> svc.submit(new SubmitBacktestCommand("NATIVE", "credito", "Ok", 1, "OTHER", null, "decisao", BacktestSourceType.UPLOAD_CSV, null), null, "a"))
            .isInstanceOf(InvalidBacktestConfigException.class);
        assertThatThrownBy(() -> svc.submit(new SubmitBacktestCommand("NATIVE", "credito", "Ok", 1, "PUBLISHED", null, "decisao", BacktestSourceType.UPLOAD_CSV, null), null, "a"))
            .isInstanceOf(InvalidBacktestConfigException.class);
        assertThatThrownBy(() -> svc.submit(cmd, null, "a"))
            .isInstanceOf(InvalidBacktestConfigException.class);

        // list, getDetail, cancel ativo e export JSON/CSV
        when(repo.findByEngine("NATIVE", "credito", null, 0, 100)).thenReturn(List.of(completed));
        when(repo.countByEngine("NATIVE", "credito", null)).thenReturn(1L);
        assertThat(svc.list("NATIVE", "credito", null, -1, 500).totalPages()).isEqualTo(1);
        assertThatThrownBy(() -> svc.getDetail("APACHE_KIE_DMN", "credito", "job-1")).isInstanceOf(BacktestNotFoundException.class);
        assertThatThrownBy(() -> svc.getDetail("NATIVE", "outro", "job-1")).isInstanceOf(BacktestNotFoundException.class);

        String csv = svc.exportReport("NATIVE", "credito", "job-1", "csv");
        assertThat(csv).contains("'=EVIL,SAFE,1");
        String json = svc.exportReport("NATIVE", "credito", "job-1", "json");
        assertThat(json).contains("transitionMatrix");
        assertThatThrownBy(() -> svc.cancel("NATIVE", "credito", "job-1"))
            .isInstanceOf(BacktestInvalidStateException.class);

        BacktestJob running = new BacktestJob(
            "job-r", "NATIVE", "credito", "Run", BacktestStatus.RUNNING, BacktestSourceType.UPLOAD_CSV,
            1, "DRAFT", null, null, "decisao", null, 2, 1, 0, 0, false, null, null, "alice", NOW, null, NOW
        );
        when(repo.findById("job-r")).thenReturn(Optional.of(running));
        assertThatThrownBy(() -> svc.exportReport("NATIVE", "credito", "job-r", "csv"))
            .isInstanceOf(BacktestInvalidStateException.class);
        assertThat(svc.cancel("NATIVE", "credito", "job-r").id()).isEqualTo("job-r");
        verify(repo).requestCancel(eq("job-r"), eq(NOW));
    }

    @Test
    void deveValidarExistenciaDeMotoresEVersoesNativoEKie() {
        BacktestRepositoryPort repo = mock(BacktestRepositoryPort.class);
        BacktestWorkerService worker = mock(BacktestWorkerService.class);
        EngineRepositoryPort engRepo = mock(EngineRepositoryPort.class);
        RuleDraftRepositoryPort draftRepo = mock(RuleDraftRepositoryPort.class);
        RuleSnapshotRepositoryPort snapRepo = mock(RuleSnapshotRepositoryPort.class);
        KieEngineRepositoryPort kieEngRepo = mock(KieEngineRepositoryPort.class);
        KieDmnDraftRepositoryPort kieDraftRepo = mock(KieDmnDraftRepositoryPort.class);
        KieDmnSnapshotRepositoryPort kieSnapRepo = mock(KieDmnSnapshotRepositoryPort.class);
        BacktestJobService svc = newSvc(repo, worker, engRepo, draftRepo, snapRepo, kieEngRepo, kieDraftRepo, kieSnapRepo);
        EngineKey key = new EngineKey("credito");

        // NATIVE erros
        assertThatThrownBy(() -> svc.submit(new SubmitBacktestCommand("NATIVE", "credito", "A", 1, "DRAFT", null, "d", BacktestSourceType.AUDIT_SAMPLE, 1), null, "a"))
            .isInstanceOf(EngineNotFoundException.class);
        when(engRepo.existsByEngineKey(key)).thenReturn(true);
        assertThatThrownBy(() -> svc.submit(new SubmitBacktestCommand("NATIVE", "credito", "A", 1, "DRAFT", null, "d", BacktestSourceType.AUDIT_SAMPLE, 1), null, "a"))
            .isInstanceOf(PublishedSnapshotNotFoundException.class);
        when(snapRepo.findByEngineKeyAndVersion(key, 1)).thenReturn(Optional.of(mock(RuleSnapshot.class)));
        assertThatThrownBy(() -> svc.submit(new SubmitBacktestCommand("NATIVE", "credito", "A", 1, "DRAFT", null, "d", BacktestSourceType.AUDIT_SAMPLE, 1), null, "a"))
            .isInstanceOf(RuleDraftNotFoundException.class);
        assertThatThrownBy(() -> svc.submit(new SubmitBacktestCommand("NATIVE", "credito", "A", 1, "PUBLISHED", 2, "d", BacktestSourceType.AUDIT_SAMPLE, 1), null, "a"))
            .isInstanceOf(PublishedSnapshotNotFoundException.class);

        // KIE erros e sucesso
        assertThatThrownBy(() -> svc.submit(new SubmitBacktestCommand("APACHE_KIE_DMN", "credito", "A", 1, "DRAFT", null, "d", BacktestSourceType.AUDIT_SAMPLE, 1), null, "a"))
            .isInstanceOf(KieEngineNotFoundException.class);
        when(kieEngRepo.existsByEngineKey(key)).thenReturn(true);
        assertThatThrownBy(() -> svc.submit(new SubmitBacktestCommand("APACHE_KIE_DMN", "credito", "A", 1, "DRAFT", null, "d", BacktestSourceType.AUDIT_SAMPLE, 1), null, "a"))
            .isInstanceOf(KieDmnPublishedSnapshotNotFoundException.class);
        when(kieSnapRepo.findByEngineKeyAndVersion(key, 1)).thenReturn(Optional.of(mock(KieDmnSnapshot.class)));
        assertThatThrownBy(() -> svc.submit(new SubmitBacktestCommand("APACHE_KIE_DMN", "credito", "A", 1, "DRAFT", null, "d", BacktestSourceType.AUDIT_SAMPLE, 1), null, "a"))
            .isInstanceOf(KieDmnDraftNotFoundException.class);
        assertThatThrownBy(() -> svc.submit(new SubmitBacktestCommand("APACHE_KIE_DMN", "credito", "A", 1, "PUBLISHED", 2, "d", BacktestSourceType.AUDIT_SAMPLE, 1), null, "a"))
            .isInstanceOf(KieDmnPublishedSnapshotNotFoundException.class);
        when(kieDraftRepo.findByEngineKey(key)).thenReturn(Optional.of(mock(KieDmnDraft.class)));
        when(repo.insert(any())).thenAnswer(inv -> inv.getArgument(0));
        assertThat(svc.submit(new SubmitBacktestCommand("APACHE_KIE_DMN", "credito", "A", 1, "DRAFT", null, "d", BacktestSourceType.AUDIT_SAMPLE, 1), null, "a").engineType())
            .isEqualTo("APACHE_KIE_DMN");
    }

    @Test
    void deveParsearCsvComAspasEVirgulas() throws Exception {
        Path csv = tempDir.resolve("sample.csv");
        Files.writeString(csv, "score,nome\n700,\"Silva, \"\"João\"\"\"\n\n600,Maria\n", StandardCharsets.UTF_8);
        List<Map<String, Object>> rows = BacktestWorkerService.parseCsv(csv);
        assertThat(rows).hasSize(2);
        assertThat(rows.getFirst()).containsEntry("score", "700").containsEntry("nome", "Silva, \"João\"");
        assertThat(rows.get(1)).containsEntry("score", "600").containsEntry("nome", "Maria");
    }
}
