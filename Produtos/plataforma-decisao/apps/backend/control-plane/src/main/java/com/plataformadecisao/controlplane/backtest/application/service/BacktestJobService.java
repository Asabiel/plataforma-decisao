package com.plataformadecisao.controlplane.backtest.application.service;

import com.plataformadecisao.controlplane.backtest.domain.exception.BacktestExceptions.BacktestFileTooLargeException;
import com.plataformadecisao.controlplane.backtest.domain.exception.BacktestExceptions.BacktestInvalidStateException;
import com.plataformadecisao.controlplane.backtest.domain.exception.BacktestExceptions.BacktestNotFoundException;
import com.plataformadecisao.controlplane.backtest.domain.exception.BacktestExceptions.BacktestRowLimitExceededException;
import com.plataformadecisao.controlplane.backtest.domain.exception.BacktestExceptions.InvalidBacktestConfigException;
import com.plataformadecisao.controlplane.backtest.domain.model.BacktestDivergenceRecord;
import com.plataformadecisao.controlplane.backtest.domain.model.BacktestJob;
import com.plataformadecisao.controlplane.backtest.domain.model.BacktestJob.BacktestSourceType;
import com.plataformadecisao.controlplane.backtest.domain.model.BacktestJob.BacktestStatus;
import com.plataformadecisao.controlplane.backtest.domain.port.out.BacktestJsonCodecPort;
import com.plataformadecisao.controlplane.backtest.domain.port.out.BacktestRepositoryPort;
import com.plataformadecisao.controlplane.engine.domain.exception.EngineNotFoundException;
import com.plataformadecisao.controlplane.engine.domain.port.out.EngineRepositoryPort;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieDmnDraftNotFoundException;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieDmnPublishedSnapshotNotFoundException;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieEngineNotFoundException;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieDmnDraftRepositoryPort;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieDmnSnapshotRepositoryPort;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieEngineRepositoryPort;
import com.plataformadecisao.controlplane.publication.domain.port.out.RuleSnapshotRepositoryPort;
import com.plataformadecisao.controlplane.ruleset.domain.exception.RuleDraftNotFoundException;
import com.plataformadecisao.controlplane.ruleset.domain.port.out.RuleDraftRepositoryPort;
import com.plataformadecisao.controlplane.sandbox.domain.exception.PublishedSnapshotNotFoundException;
import com.plataformadecisao.core.backtest.BacktestImpactAggregator;
import com.plataformadecisao.core.backtest.BacktestImpactSummary;
import com.plataformadecisao.core.backtest.TransitionMatrixEntry;
import com.plataformadecisao.core.engine.EngineKey;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Orquestra submissão, validação de limites, cancelamento, leitura e exportação de jobs de backtesting (US-023, RN-024).
 */
public class BacktestJobService {

    private final BacktestRepositoryPort repository;
    private final BacktestWorkerService workerService;
    private final EngineRepositoryPort engineRepository;
    private final RuleDraftRepositoryPort ruleDraftRepository;
    private final RuleSnapshotRepositoryPort ruleSnapshotRepository;
    private final KieEngineRepositoryPort kieEngineRepository;
    private final KieDmnDraftRepositoryPort kieDraftRepository;
    private final KieDmnSnapshotRepositoryPort kieSnapshotRepository;
    private final BacktestJsonCodecPort jsonCodec;
    private final Clock clock;
    private final long maxFileBytes;
    private final int maxRows;
    private final long ttlDays;
    private final Path stagingDir;

    public BacktestJobService(
        BacktestRepositoryPort repository,
        BacktestWorkerService workerService,
        EngineRepositoryPort engineRepository,
        RuleDraftRepositoryPort ruleDraftRepository,
        RuleSnapshotRepositoryPort ruleSnapshotRepository,
        KieEngineRepositoryPort kieEngineRepository,
        KieDmnDraftRepositoryPort kieDraftRepository,
        KieDmnSnapshotRepositoryPort kieSnapshotRepository,
        BacktestJsonCodecPort jsonCodec,
        Clock clock,
        long maxFileBytes,
        int maxRows,
        long ttlDays,
        Path stagingDir
    ) {
        this.repository = repository;
        this.workerService = workerService;
        this.engineRepository = engineRepository;
        this.ruleDraftRepository = ruleDraftRepository;
        this.ruleSnapshotRepository = ruleSnapshotRepository;
        this.kieEngineRepository = kieEngineRepository;
        this.kieDraftRepository = kieDraftRepository;
        this.kieSnapshotRepository = kieSnapshotRepository;
        this.jsonCodec = jsonCodec;
        this.clock = clock;
        this.maxFileBytes = maxFileBytes;
        this.maxRows = maxRows;
        this.ttlDays = Math.max(1L, ttlDays);
        this.stagingDir = stagingDir;
    }

    public BacktestJob submit(SubmitBacktestCommand cmd, InputStream fileStream, String actorId) {
        Objects.requireNonNull(cmd, "SubmitBacktestCommand é obrigatório.");
        if (cmd.name() == null || cmd.name().isBlank()) {
            throw new InvalidBacktestConfigException("name é obrigatório.");
        }
        if (cmd.primaryOutputField() == null || cmd.primaryOutputField().isBlank()) {
            throw new InvalidBacktestConfigException("primaryOutputField é obrigatório.");
        }
        if (cmd.baselineVersion() < 1) {
            throw new InvalidBacktestConfigException("baselineVersion deve ser >= 1.");
        }
        String candidateTarget = cmd.candidateTarget() == null ? "DRAFT" : cmd.candidateTarget().trim().toUpperCase();
        if (!"DRAFT".equals(candidateTarget) && !"PUBLISHED".equals(candidateTarget)) {
            throw new InvalidBacktestConfigException("candidateTarget deve ser DRAFT ou PUBLISHED.");
        }
        if ("PUBLISHED".equals(candidateTarget) && (cmd.candidateVersion() == null || cmd.candidateVersion() < 1)) {
            throw new InvalidBacktestConfigException("candidateVersion >= 1 é obrigatória quando candidateTarget=PUBLISHED.");
        }

        ensureEngineAndVersions(cmd.engineType(), cmd.engineKey(), cmd.baselineVersion(), candidateTarget, cmd.candidateVersion());

        BacktestSourceType sourceType = cmd.sourceType() == null ? BacktestSourceType.UPLOAD_CSV : cmd.sourceType();
        String jobId = UUID.randomUUID().toString();
        String uploadPathStr = null;
        long totalRows;

        if (sourceType == BacktestSourceType.AUDIT_SAMPLE) {
            int reqLimit = cmd.sampleLimit() == null ? 1000 : cmd.sampleLimit();
            if (reqLimit < 1 || reqLimit > maxRows) {
                throw new BacktestRowLimitExceededException(maxRows);
            }
            totalRows = reqLimit;
        } else {
            if (fileStream == null) {
                throw new InvalidBacktestConfigException("Arquivo de entrada é obrigatório para " + sourceType + ".");
            }
            Path staged = saveStreamWithLimit(jobId, sourceType, fileStream);
            uploadPathStr = staged.toString();
            totalRows = countRowsAndValidate(staged, sourceType);
        }

        Instant now = Instant.now(clock);
        BacktestJob job = new BacktestJob(
            jobId, cmd.engineType(), cmd.engineKey(), cmd.name().trim(),
            BacktestStatus.QUEUED, sourceType, cmd.baselineVersion(), candidateTarget,
            "PUBLISHED".equals(candidateTarget) ? cmd.candidateVersion() : null,
            null, cmd.primaryOutputField().trim(), uploadPathStr,
            totalRows, 0, 0, 0, false, null, null, actorId, now, null, now.plus(Duration.ofDays(ttlDays))
        );
        BacktestJob saved = repository.insert(job);
        workerService.executeAsync(saved.id());
        return saved;
    }

    public BacktestPage list(String engineType, String engineKey, BacktestStatus status, int page, int size) {
        int safePage = Math.max(0, page);
        int safeSize = Math.max(1, Math.min(size, 100));
        List<BacktestJob> items = repository.findByEngine(engineType, engineKey, status, safePage, safeSize);
        long total = repository.countByEngine(engineType, engineKey, status);
        return new BacktestPage(items, safePage, safeSize, total, (int) Math.ceil((double) total / safeSize));
    }

    public BacktestJob getDetail(String engineType, String engineKey, String jobId) {
        BacktestJob job = repository.findById(jobId).orElseThrow(() -> new BacktestNotFoundException(jobId));
        if (!job.engineType().equals(engineType) || !job.engineKey().equals(engineKey)) {
            throw new BacktestNotFoundException(jobId);
        }
        return job;
    }

    public BacktestJob cancel(String engineType, String engineKey, String jobId) {
        BacktestJob job = getDetail(engineType, engineKey, jobId);
        if (job.status() == BacktestStatus.COMPLETED || job.status() == BacktestStatus.CANCELLED || job.status() == BacktestStatus.FAILED) {
            throw new BacktestInvalidStateException("INVALID_STATE", "Job já finalizado com status " + job.status() + ".");
        }
        repository.requestCancel(jobId, Instant.now(clock));
        return repository.findById(jobId).orElse(job);
    }

    public DivergencePage listDivergences(String engineType, String engineKey, String jobId, String fromValue, String toValue, int page, int size) {
        getDetail(engineType, engineKey, jobId);
        int safePage = Math.max(0, page);
        int safeSize = Math.max(1, Math.min(size, 100));
        List<BacktestDivergenceRecord> items = repository.findResults(jobId, fromValue, toValue, safePage, safeSize);
        long total = repository.countResults(jobId, fromValue, toValue);
        return new DivergencePage(items, safePage, safeSize, total, (int) Math.ceil((double) total / safeSize));
    }

    public String exportReport(String engineType, String engineKey, String jobId, String format) {
        BacktestJob job = getDetail(engineType, engineKey, jobId);
        if (job.status() != BacktestStatus.COMPLETED || job.impactSummary() == null) {
            throw new BacktestInvalidStateException("JOB_NOT_COMPLETED", "Relatório disponível apenas após conclusão do job.");
        }
        if ("csv".equalsIgnoreCase(format)) {
            return buildCsvReport(job.impactSummary());
        }
        return jsonCodec.writeJson(job.impactSummary());
    }

    private String buildCsvReport(BacktestImpactSummary summary) {
        StringBuilder sb = new StringBuilder();
        sb.append("fromValue,toValue,count\n");
        for (TransitionMatrixEntry entry : summary.transitionMatrix()) {
            sb.append(BacktestImpactAggregator.sanitizeCsvCell(entry.fromValue())).append(',')
                .append(BacktestImpactAggregator.sanitizeCsvCell(entry.toValue())).append(',')
                .append(entry.count()).append('\n');
        }
        return sb.toString();
    }

    private Path saveStreamWithLimit(String jobId, BacktestSourceType sourceType, InputStream in) {
        try {
            Files.createDirectories(stagingDir);
            String ext = sourceType == BacktestSourceType.UPLOAD_JSON ? ".json" : ".csv";
            Path target = stagingDir.resolve(jobId + ext);
            long written = 0;
            byte[] buf = new byte[8192];
            try (OutputStream out = Files.newOutputStream(target)) {
                int read;
                while ((read = in.read(buf)) != -1) {
                    written += read;
                    if (written > maxFileBytes) {
                        out.close();
                        Files.deleteIfExists(target);
                        throw new BacktestFileTooLargeException(maxFileBytes);
                    }
                    out.write(buf, 0, read);
                }
            }
            return target;
        } catch (IOException ex) {
            throw new IllegalStateException("Falha ao gravar arquivo temporário de backtesting.", ex);
        }
    }

    private long countRowsAndValidate(Path file, BacktestSourceType sourceType) {
        try {
            if (sourceType == BacktestSourceType.UPLOAD_JSON) {
                long count = jsonCodec.countJsonArrayItems(file);
                if (count > maxRows) {
                    Files.deleteIfExists(file);
                    throw new BacktestRowLimitExceededException(maxRows);
                }
                return count;
            }
            long count = 0;
            try (BufferedReader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                reader.readLine(); // cabeçalho
                String line;
                while ((line = reader.readLine()) != null) {
                    if (!line.isBlank()) {
                        count++;
                        if (count > maxRows) {
                            Files.deleteIfExists(file);
                            throw new BacktestRowLimitExceededException(maxRows);
                        }
                    }
                }
            }
            return count;
        } catch (IOException ex) {
            throw new IllegalStateException("Falha ao validar linhas do arquivo de backtesting.", ex);
        }
    }

    private void ensureEngineAndVersions(String engineType, String engineKey, int baselineVersion, String candidateTarget, Integer candidateVersion) {
        EngineKey key = new EngineKey(engineKey);
        if ("APACHE_KIE_DMN".equals(engineType)) {
            if (!kieEngineRepository.existsByEngineKey(key)) {
                throw new KieEngineNotFoundException(engineKey);
            }
            if (kieSnapshotRepository.findByEngineKeyAndVersion(key, baselineVersion).isEmpty()) {
                throw new KieDmnPublishedSnapshotNotFoundException(engineKey, baselineVersion);
            }
            if ("DRAFT".equals(candidateTarget)) {
                if (kieDraftRepository.findByEngineKey(key).isEmpty()) {
                    throw new KieDmnDraftNotFoundException(engineKey);
                }
            } else if (kieSnapshotRepository.findByEngineKeyAndVersion(key, candidateVersion).isEmpty()) {
                throw new KieDmnPublishedSnapshotNotFoundException(engineKey, candidateVersion);
            }
            return;
        }
        if (!engineRepository.existsByEngineKey(key)) {
            throw new EngineNotFoundException(engineKey);
        }
        if (ruleSnapshotRepository.findByEngineKeyAndVersion(key, baselineVersion).isEmpty()) {
            throw new PublishedSnapshotNotFoundException(engineKey, baselineVersion);
        }
        if ("DRAFT".equals(candidateTarget)) {
            if (ruleDraftRepository.findByEngineKey(key).isEmpty()) {
                throw new RuleDraftNotFoundException(engineKey);
            }
        } else if (ruleSnapshotRepository.findByEngineKeyAndVersion(key, candidateVersion).isEmpty()) {
            throw new PublishedSnapshotNotFoundException(engineKey, candidateVersion);
        }
    }

    public record SubmitBacktestCommand(
        String engineType,
        String engineKey,
        String name,
        int baselineVersion,
        String candidateTarget,
        Integer candidateVersion,
        String primaryOutputField,
        BacktestSourceType sourceType,
        Integer sampleLimit
    ) {}

    public record BacktestPage(List<BacktestJob> items, int page, int size, long totalElements, int totalPages) {}
    public record DivergencePage(List<BacktestDivergenceRecord> items, int page, int size, long totalElements, int totalPages) {}
}
