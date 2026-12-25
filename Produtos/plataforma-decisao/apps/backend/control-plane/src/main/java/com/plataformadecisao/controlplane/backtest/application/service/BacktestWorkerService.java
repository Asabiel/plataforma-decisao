package com.plataformadecisao.controlplane.backtest.application.service;

import com.plataformadecisao.controlplane.audit.application.service.AuditQueryService;
import com.plataformadecisao.controlplane.audit.domain.model.DecisionAuditEntry;
import com.plataformadecisao.controlplane.backtest.domain.model.BacktestDivergenceRecord;
import com.plataformadecisao.controlplane.backtest.domain.model.BacktestJob;
import com.plataformadecisao.controlplane.backtest.domain.model.BacktestJob.BacktestSourceType;
import com.plataformadecisao.controlplane.backtest.domain.port.out.BacktestJsonCodecPort;
import com.plataformadecisao.controlplane.backtest.domain.port.out.BacktestRepositoryPort;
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
import com.plataformadecisao.core.audit.PiiMasker;
import com.plataformadecisao.core.backtest.BacktestImpactAggregator;
import com.plataformadecisao.core.backtest.BacktestImpactSummary;
import com.plataformadecisao.core.engine.EngineContract;
import com.plataformadecisao.core.engine.EngineKey;
import com.plataformadecisao.core.engine.FieldType;
import com.plataformadecisao.core.engine.InputFieldDefinition;
import com.plataformadecisao.core.evaluation.EvaluationResult;
import com.plataformadecisao.core.evaluation.RuleEvaluator;
import com.plataformadecisao.core.rule.DecisionTableDefinition;
import java.io.BufferedReader;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Semaphore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Worker streaming em Virtual Threads para execução assíncrona de jobs de backtesting (US-023, RN-024).
 * Reutiliza {@link RuleEvaluator} e {@link KieDmnEvaluatorPort#compile(String)} (pré-compilação única por job).
 */
public class BacktestWorkerService {

    private static final Logger log = LoggerFactory.getLogger(BacktestWorkerService.class);
    private static final int BATCH_SIZE = 500;

    private final BacktestRepositoryPort repository;
    private final EngineRepositoryPort engineRepository;
    private final RuleDraftRepositoryPort ruleDraftRepository;
    private final RuleSnapshotRepositoryPort ruleSnapshotRepository;
    private final KieEngineRepositoryPort kieEngineRepository;
    private final KieDmnDraftRepositoryPort kieDraftRepository;
    private final KieDmnSnapshotRepositoryPort kieSnapshotRepository;
    private final KieDmnEvaluatorPort kieEvaluator;
    private final AuditQueryService auditQueryService;
    private final RuleEvaluator ruleEvaluator;
    private final BacktestJsonCodecPort jsonCodec;
    private final Clock clock;
    private final Semaphore concurrencyLimiter;
    private final String maskingSalt;
    private final String claimOwner;

    public BacktestWorkerService(
        BacktestRepositoryPort repository,
        EngineRepositoryPort engineRepository,
        RuleDraftRepositoryPort ruleDraftRepository,
        RuleSnapshotRepositoryPort ruleSnapshotRepository,
        KieEngineRepositoryPort kieEngineRepository,
        KieDmnDraftRepositoryPort kieDraftRepository,
        KieDmnSnapshotRepositoryPort kieSnapshotRepository,
        KieDmnEvaluatorPort kieEvaluator,
        AuditQueryService auditQueryService,
        RuleEvaluator ruleEvaluator,
        BacktestJsonCodecPort jsonCodec,
        Clock clock,
        int maxConcurrentJobs,
        String maskingSalt,
        String claimOwner
    ) {
        this.repository = repository;
        this.engineRepository = engineRepository;
        this.ruleDraftRepository = ruleDraftRepository;
        this.ruleSnapshotRepository = ruleSnapshotRepository;
        this.kieEngineRepository = kieEngineRepository;
        this.kieDraftRepository = kieDraftRepository;
        this.kieSnapshotRepository = kieSnapshotRepository;
        this.kieEvaluator = kieEvaluator;
        this.auditQueryService = auditQueryService;
        this.ruleEvaluator = ruleEvaluator;
        this.jsonCodec = jsonCodec;
        this.clock = clock;
        this.concurrencyLimiter = new Semaphore(Math.max(1, maxConcurrentJobs));
        this.maskingSalt = maskingSalt == null ? "" : maskingSalt;
        this.claimOwner = (claimOwner == null || claimOwner.isBlank()) ? "control-plane" : claimOwner;
    }

    public void executeAsync(String jobId) {
        Thread.ofVirtual().name("backtest-" + jobId).start(() -> runJob(jobId));
    }

    public void runJob(String jobId) {
        boolean acquired = false;
        Path uploadPath = null;
        try {
            concurrencyLimiter.acquire();
            acquired = true;
            Optional<BacktestJob> claimedOpt = repository.claimNextQueued(jobId, Instant.now(clock).plus(Duration.ofMinutes(10)), claimOwner);
            if (claimedOpt.isEmpty()) {
                return;
            }
            BacktestJob job = claimedOpt.get();
            uploadPath = (job.uploadFilePath() != null && !job.uploadFilePath().isBlank()) ? Path.of(job.uploadFilePath()) : null;

            List<Map<String, Object>> rows = loadRows(job, uploadPath);
            if ("APACHE_KIE_DMN".equals(job.engineType())) {
                runKie(job, rows);
            } else {
                runNative(job, rows);
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            repository.markFailed(jobId, "Execução interrompida.", Instant.now(clock));
        } catch (Exception ex) {
            log.warn("Falha no job de backtesting {}: {}", jobId, ex.getMessage());
            repository.markFailed(jobId, ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage(), Instant.now(clock));
        } finally {
            if (uploadPath != null) {
                try {
                    Files.deleteIfExists(uploadPath);
                } catch (IOException ignored) {
                    // melhor esforço na limpeza do arquivo temporário
                }
            }
            if (acquired) {
                concurrencyLimiter.release();
            }
        }
    }

    private void runNative(BacktestJob job, List<Map<String, Object>> rows) {
        EngineKey key = new EngineKey(job.engineKey());
        RuleSnapshot baseline = ruleSnapshotRepository.findByEngineKeyAndVersion(key, job.baselineVersion())
            .orElseThrow(() -> new IllegalStateException("Baseline v" + job.baselineVersion() + " não encontrada."));
        EngineContract candidateContract;
        DecisionTableDefinition candidateTable;
        AuditPolicy auditPolicy = baseline.auditPolicy();
        if ("DRAFT".equalsIgnoreCase(job.candidateTarget())) {
            RuleDraft draft = ruleDraftRepository.findByEngineKey(key)
                .orElseThrow(() -> new IllegalStateException("Rascunho ativo não encontrado."));
            candidateContract = engineRepository.findByEngineKey(key).map(e -> {
                return e.contract();
            }).orElse(baseline.contractSnapshot());
            candidateTable = draft.ruleDefinition();
        } else {
            RuleSnapshot cand = ruleSnapshotRepository.findByEngineKeyAndVersion(key, job.candidateVersion())
                .orElseThrow(() -> new IllegalStateException("Candidata v" + job.candidateVersion() + " não encontrada."));
            candidateContract = cand.contractSnapshot();
            candidateTable = cand.ruleDefinition();
        }
        Set<String> maskedFields = auditPolicy.maskedFieldSet();
        BacktestImpactAggregator aggregator = new BacktestImpactAggregator();
        List<BacktestDivergenceRecord> buffer = new ArrayList<>(BATCH_SIZE);
        long processed = 0;
        long changed = 0;
        long errors = 0;

        for (int i = 0; i < rows.size(); i++) {
            if (i % BATCH_SIZE == 0 && i > 0) {
                flush(buffer);
                repository.updateProgress(job.id(), processed, changed, errors);
                if (repository.isCancelRequested(job.id())) {
                    repository.markCancelled(job.id(), processed, changed, errors, Instant.now(clock));
                    return;
                }
            }
            Map<String, Object> raw = rows.get(i);
            Map<String, Object> typed = coerceNativeInput(raw, baseline.contractSnapshot());
            processed++;
            try {
                EvaluationResult baseRes = ruleEvaluator.evaluate(baseline.ruleDefinition(), baseline.contractSnapshot(), typed);
                EvaluationResult candRes = ruleEvaluator.evaluate(candidateTable, candidateContract, typed);
                String fromVal = BacktestImpactAggregator.normalizeValue(baseRes.output().get(job.primaryOutputField()));
                String toVal = BacktestImpactAggregator.normalizeValue(candRes.output().get(job.primaryOutputField()));
                boolean isChanged = !Objects.equals(baseRes.output(), candRes.output()) || baseRes.matched() != candRes.matched();
                aggregator.recordSuccess(fromVal, toVal, isChanged, baseRes.durationMicros() / 1000.0, candRes.durationMicros() / 1000.0);
                if (isChanged) {
                    changed++;
                    Map<String, Object> maskedIn = PiiMasker.maskMap(typed, maskedFields, auditPolicy.maskingMode(), maskingSalt);
                    buffer.add(new BacktestDivergenceRecord(
                        UUID.randomUUID().toString(), job.id(), i + 1L, maskedIn,
                        baseRes.output(), candRes.output(), true, null, fromVal, toVal, job.expiresAt()
                    ));
                }
            } catch (RuntimeException ex) {
                errors++;
                aggregator.recordError();
                Map<String, Object> maskedIn = PiiMasker.maskMap(raw, maskedFields, auditPolicy.maskingMode(), maskingSalt);
                buffer.add(new BacktestDivergenceRecord(
                    UUID.randomUUID().toString(), job.id(), i + 1L, maskedIn,
                    Map.of(), Map.of(), false, ex.getMessage(), "ERROR", "ERROR", job.expiresAt()
                ));
            }
        }
        flush(buffer);
        BacktestImpactSummary summary = aggregator.buildSummary();
        repository.markCompleted(job.id(), rows.size(), processed, changed, errors, summary, Instant.now(clock));
    }

    private void runKie(BacktestJob job, List<Map<String, Object>> rows) {
        EngineKey key = new EngineKey(job.engineKey());
        KieDmnSnapshot baseline = kieSnapshotRepository.findByEngineKeyAndVersion(key, job.baselineVersion())
            .orElseThrow(() -> new IllegalStateException("Baseline DMN v" + job.baselineVersion() + " não encontrada."));
        String candidateXml;
        AuditPolicy auditPolicy = baseline.auditPolicy();
        if ("DRAFT".equalsIgnoreCase(job.candidateTarget())) {
            KieDmnDraft draft = kieDraftRepository.findByEngineKey(key)
                .orElseThrow(() -> new IllegalStateException("Rascunho DMN ativo não encontrado."));
            candidateXml = draft.dmnXml();
        } else {
            KieDmnSnapshot cand = kieSnapshotRepository.findByEngineKeyAndVersion(key, job.candidateVersion())
                .orElseThrow(() -> new IllegalStateException("Candidata DMN v" + job.candidateVersion() + " não encontrada."));
            candidateXml = cand.dmnXml();
        }
        CompiledDmnHandle baseHandle = kieEvaluator.compile(baseline.dmnXml());
        CompiledDmnHandle candHandle = kieEvaluator.compile(candidateXml);
        Set<String> maskedFields = auditPolicy.maskedFieldSet();
        BacktestImpactAggregator aggregator = new BacktestImpactAggregator();
        List<BacktestDivergenceRecord> buffer = new ArrayList<>(BATCH_SIZE);
        long processed = 0;
        long changed = 0;
        long errors = 0;

        for (int i = 0; i < rows.size(); i++) {
            if (i % BATCH_SIZE == 0 && i > 0) {
                flush(buffer);
                repository.updateProgress(job.id(), processed, changed, errors);
                if (repository.isCancelRequested(job.id())) {
                    repository.markCancelled(job.id(), processed, changed, errors, Instant.now(clock));
                    return;
                }
            }
            Map<String, Object> raw = rows.get(i);
            processed++;
            try {
                KieDmnEvaluationResult baseRes = baseHandle.evaluate(raw, List.of());
                KieDmnEvaluationResult candRes = candHandle.evaluate(raw, List.of());
                String fromVal = BacktestImpactAggregator.normalizeValue(baseRes.outputs().get(job.primaryOutputField()));
                String toVal = BacktestImpactAggregator.normalizeValue(candRes.outputs().get(job.primaryOutputField()));
                boolean isChanged = !Objects.equals(baseRes.outputs(), candRes.outputs()) || baseRes.hasErrors() != candRes.hasErrors();
                aggregator.recordSuccess(fromVal, toVal, isChanged, baseRes.durationMicros() / 1000.0, candRes.durationMicros() / 1000.0);
                if (isChanged) {
                    changed++;
                    Map<String, Object> maskedIn = PiiMasker.maskMap(raw, maskedFields, auditPolicy.maskingMode(), maskingSalt);
                    buffer.add(new BacktestDivergenceRecord(
                        UUID.randomUUID().toString(), job.id(), i + 1L, maskedIn,
                        baseRes.outputs(), candRes.outputs(), true, null, fromVal, toVal, job.expiresAt()
                    ));
                }
            } catch (RuntimeException ex) {
                errors++;
                aggregator.recordError();
                Map<String, Object> maskedIn = PiiMasker.maskMap(raw, maskedFields, auditPolicy.maskingMode(), maskingSalt);
                buffer.add(new BacktestDivergenceRecord(
                    UUID.randomUUID().toString(), job.id(), i + 1L, maskedIn,
                    Map.of(), Map.of(), false, ex.getMessage(), "ERROR", "ERROR", job.expiresAt()
                ));
            }
        }
        flush(buffer);
        BacktestImpactSummary summary = aggregator.buildSummary();
        repository.markCompleted(job.id(), rows.size(), processed, changed, errors, summary, Instant.now(clock));
    }

    private void flush(List<BacktestDivergenceRecord> buffer) {
        if (!buffer.isEmpty()) {
            repository.saveResultsBatch(List.copyOf(buffer));
            buffer.clear();
        }
    }

    private List<Map<String, Object>> loadRows(BacktestJob job, Path uploadPath) throws IOException {
        if (job.sourceType() == BacktestSourceType.AUDIT_SAMPLE) {
            int limit = (int) Math.min(Math.max(1, job.totalRows()), 50_000L);
            List<DecisionAuditEntry> samples = auditQueryService.findRecentSamples(job.engineType(), job.engineKey(), limit);
            return samples.stream().map(DecisionAuditEntry::inputMasked).toList();
        }
        if (uploadPath == null || !Files.exists(uploadPath)) {
            return List.of();
        }
        if (job.sourceType() == BacktestSourceType.UPLOAD_JSON) {
            return jsonCodec.readJsonArray(uploadPath);
        }
        return parseCsv(uploadPath);
    }

    public static List<Map<String, Object>> parseCsv(Path path) throws IOException {
        List<Map<String, Object>> rows = new ArrayList<>();
        try (BufferedReader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            String headerLine = reader.readLine();
            if (headerLine == null || headerLine.isBlank()) {
                return rows;
            }
            List<String> headers = splitCsvLine(headerLine);
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.isBlank()) {
                    continue;
                }
                List<String> values = splitCsvLine(line);
                Map<String, Object> row = new LinkedHashMap<>();
                for (int i = 0; i < headers.size(); i++) {
                    String val = i < values.size() ? values.get(i) : null;
                    row.put(headers.get(i).trim(), val);
                }
                rows.add(row);
            }
        }
        return rows;
    }

    private static List<String> splitCsvLine(String line) {
        List<String> out = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        boolean inQuotes = false;
        for (int i = 0; i < line.length(); i++) {
            char ch = line.charAt(i);
            if (ch == '"') {
                if (inQuotes && i + 1 < line.length() && line.charAt(i + 1) == '"') {
                    cur.append('"');
                    i++;
                } else {
                    inQuotes = !inQuotes;
                }
            } else if (ch == ',' && !inQuotes) {
                out.add(cur.toString());
                cur.setLength(0);
            } else {
                cur.append(ch);
            }
        }
        out.add(cur.toString());
        return out;
    }

    static Map<String, Object> coerceNativeInput(Map<String, Object> raw, EngineContract contract) {
        Map<String, Object> coerced = new LinkedHashMap<>(raw);
        for (InputFieldDefinition field : contract.inputFields()) {
            Object val = coerced.get(field.name());
            if (val instanceof String s && !s.isBlank()) {
                if (field.type() == FieldType.NUMBER) {
                    try {
                        coerced.put(field.name(), new BigDecimal(s.trim()));
                    } catch (NumberFormatException ignored) {
                        // deixa validador acusar erro na linha
                    }
                } else if (field.type() == FieldType.BOOLEAN) {
                    if ("true".equalsIgnoreCase(s.trim()) || "false".equalsIgnoreCase(s.trim())) {
                        coerced.put(field.name(), Boolean.parseBoolean(s.trim()));
                    }
                }
            }
        }
        return coerced;
    }
}
