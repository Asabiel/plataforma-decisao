package com.plataformadecisao.kieruntime.evaluation.application.service;

import com.plataformadecisao.core.audit.AuditPolicy;
import com.plataformadecisao.core.audit.DecisionAuditRecord;
import com.plataformadecisao.core.audit.PiiMasker;
import com.plataformadecisao.core.enrichment.EnrichmentOutcome;
import com.plataformadecisao.kieruntime.enrichment.application.service.KieEnrichmentService;
import com.plataformadecisao.kieruntime.ml.application.service.KieMlModelExecutionService;
import com.plataformadecisao.core.experiment.DecisionVariant;
import com.plataformadecisao.core.experiment.DeterministicTrafficSplitter;
import com.plataformadecisao.core.experiment.ExperimentMode;
import com.plataformadecisao.core.experiment.ExperimentPolicy;
import com.plataformadecisao.core.experiment.ExperimentStatus;
import com.plataformadecisao.kieruntime.evaluation.domain.exception.KieEngineNotReadyException;
import com.plataformadecisao.kieruntime.evaluation.domain.model.ActiveKieExperimentSlot;
import com.plataformadecisao.kieruntime.evaluation.domain.model.CompiledKieSnapshot;
import com.plataformadecisao.kieruntime.evaluation.domain.model.CompiledKieSnapshotMetadata;
import com.plataformadecisao.kieruntime.evaluation.domain.model.KieEvaluationCommand;
import com.plataformadecisao.kieruntime.evaluation.domain.model.KieEvaluationOutcome;
import com.plataformadecisao.kieruntime.evaluation.domain.model.KieEvaluationResult;
import com.plataformadecisao.kieruntime.evaluation.domain.model.KieRuntimeIdentity;
import com.plataformadecisao.kieruntime.evaluation.domain.model.KieRuntimeState;
import com.plataformadecisao.kieruntime.evaluation.domain.port.in.EvaluateKieDmnUseCase;
import com.plataformadecisao.kieruntime.evaluation.domain.port.in.GetKieRuntimeInfoUseCase;
import com.plataformadecisao.kieruntime.evaluation.domain.port.out.CompiledKieDmnEvaluatorPort;
import com.plataformadecisao.kieruntime.evaluation.domain.port.out.CompiledKieSnapshotStorePort;
import com.plataformadecisao.kieruntime.evaluation.domain.port.out.KieAuditEventDispatcherPort;
import com.plataformadecisao.kieruntime.evaluation.domain.port.out.KieExecutionRateTrackerPort;
import com.plataformadecisao.kieruntime.evaluation.domain.port.out.KieExperimentSlotStorePort;
import com.plataformadecisao.kieruntime.evaluation.domain.port.out.KieRuntimeMetricsPort;
import com.plataformadecisao.kieruntime.evaluation.domain.port.out.KieShadowEvaluationDispatcherPort;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Serviço de aplicação lock-free para avaliação síncrona DMN sobre modelo já pré-compilado (RN-008, RN-015).
 * Suporta Shadow Mode / Champion-Challenger (RN-023) e trilha de auditoria LGPD não-bloqueante (RN-025).
 */
public class KieRuntimeEvaluationService implements EvaluateKieDmnUseCase, GetKieRuntimeInfoUseCase {

    private static final Logger log = LoggerFactory.getLogger(KieRuntimeEvaluationService.class);

    private final KieRuntimeIdentity identity;
    private final CompiledKieSnapshotStorePort snapshotStore;
    private final CompiledKieDmnEvaluatorPort evaluatorPort;
    private final KieRuntimeMetricsPort metricsPort;
    private final KieExecutionRateTrackerPort executionRateTracker;
    private final String nodeName;
    private final String podNamespace;
    private KieExperimentSlotStorePort experimentSlotStore = KieExperimentSlotStorePort.NOOP;
    private KieShadowEvaluationDispatcherPort shadowDispatcher = KieShadowEvaluationDispatcherPort.NOOP;
    private KieAuditEventDispatcherPort auditDispatcher = KieAuditEventDispatcherPort.NOOP;
    private String maskingSalt = "";
    private boolean includeTrace = true;
    private KieEnrichmentService enrichmentService = KieEnrichmentService.NOOP;
    private KieMlModelExecutionService mlModelService = KieMlModelExecutionService.NOOP;

    public KieRuntimeEvaluationService(
        KieRuntimeIdentity identity,
        CompiledKieSnapshotStorePort snapshotStore,
        CompiledKieDmnEvaluatorPort evaluatorPort,
        KieRuntimeMetricsPort metricsPort
    ) {
        this(identity, snapshotStore, evaluatorPort, metricsPort, KieExecutionRateTrackerPort.NOOP, null, null);
    }

    public KieRuntimeEvaluationService(
        KieRuntimeIdentity identity,
        CompiledKieSnapshotStorePort snapshotStore,
        CompiledKieDmnEvaluatorPort evaluatorPort,
        KieRuntimeMetricsPort metricsPort,
        KieExecutionRateTrackerPort executionRateTracker,
        String nodeName,
        String podNamespace
    ) {
        this.identity = Objects.requireNonNull(identity);
        this.snapshotStore = Objects.requireNonNull(snapshotStore);
        this.evaluatorPort = Objects.requireNonNull(evaluatorPort);
        this.metricsPort = Objects.requireNonNull(metricsPort);
        this.executionRateTracker = Objects.requireNonNull(executionRateTracker);
        this.nodeName = (nodeName == null || nodeName.isBlank()) ? null : nodeName.trim();
        this.podNamespace = (podNamespace == null || podNamespace.isBlank()) ? null : podNamespace.trim();
    }

    public void configureOnda2(
        KieExperimentSlotStorePort experimentSlotStore,
        KieShadowEvaluationDispatcherPort shadowDispatcher,
        KieAuditEventDispatcherPort auditDispatcher,
        String maskingSalt,
        boolean includeTrace
    ) {
        this.experimentSlotStore = experimentSlotStore == null ? KieExperimentSlotStorePort.NOOP : experimentSlotStore;
        this.shadowDispatcher = shadowDispatcher == null ? KieShadowEvaluationDispatcherPort.NOOP : shadowDispatcher;
        this.auditDispatcher = auditDispatcher == null ? KieAuditEventDispatcherPort.NOOP : auditDispatcher;
        this.maskingSalt = maskingSalt == null ? "" : maskingSalt;
        this.includeTrace = includeTrace;
    }

    public void configureEnrichment(KieEnrichmentService enrichmentService) {
        this.enrichmentService = enrichmentService == null ? KieEnrichmentService.NOOP : enrichmentService;
    }

    public void configureMlModels(KieMlModelExecutionService mlModelService) {
        this.mlModelService = mlModelService == null ? KieMlModelExecutionService.NOOP : mlModelService;
    }

    @Override
    public KieEvaluationOutcome evaluate(KieEvaluationCommand command) {
        Objects.requireNonNull(command, "KieEvaluationCommand é obrigatório.");
        String decisionId = UUID.randomUUID().toString();
        Optional<ActiveKieExperimentSlot> activeSlotOpt = experimentSlotStore.activeSlot()
            .filter(s -> s.policy().status() == ExperimentStatus.ACTIVE);

        CompiledKieSnapshot snapshot;
        DecisionVariant variant = DecisionVariant.CHAMPION;
        ActiveKieExperimentSlot shadowSlot = null;

        if (activeSlotOpt.isPresent()) {
            ActiveKieExperimentSlot slot = activeSlotOpt.get();
            ExperimentPolicy policy = slot.policy();
            if (policy.mode() == ExperimentMode.SHADOW) {
                snapshot = slot.championSnapshot();
                shadowSlot = slot;
            } else {
                variant = DeterministicTrafficSplitter.selectVariant(policy, command.routingKey(), command.input(), command.correlationId());
                snapshot = variant == DecisionVariant.CHALLENGER ? slot.challengerSnapshot() : slot.championSnapshot();
            }
        } else {
            snapshot = snapshotStore.current()
                .orElseThrow(() -> new KieEngineNotReadyException(identity.configuredEngineKey().value()));
        }

        EnrichmentOutcome enrichment = enrichmentService.enrich(command.input());
        KieMlModelExecutionService.MlExecutionOutcome mlOutcome = mlModelService.execute(enrichment.enrichedInput());
        Map<String, Object> effectiveInput = mlOutcome.enrichedInput();

        KieEvaluationResult result = evaluatorPort.evaluate(snapshot, effectiveInput, command.decisionNames());
        double evaluationTimeMs = Math.round((result.durationMicros() / 1_000.0) * 1000.0) / 1000.0;
        executionRateTracker.recordExecution();
        CompiledKieSnapshotMetadata meta = snapshot.metadata();

        metricsPort.recordEvaluation(
            identity.configuredEngineKey().value(),
            result.hasErrors(),
            result.durationMicros()
        );

        if (shadowSlot != null) {
            shadowDispatcher.dispatch(
                shadowSlot.policy(),
                shadowSlot.championSnapshot(),
                shadowSlot.challengerSnapshot(),
                effectiveInput,
                command.decisionNames(),
                decisionId,
                result.outputs(),
                result.hasErrors(),
                evaluationTimeMs
            );
        }

        emitAuditNonBlocking(decisionId, command.correlationId(), meta, variant.name(), effectiveInput, result, evaluationTimeMs);

        log.info(
            "Decisão DMN avaliada: decisionId={}, engineKey={}, instanceId={}, ruleVersion={}, variant={}, decisionCount={}, hasErrors={}, evaluationTimeMs={}",
            decisionId,
            identity.configuredEngineKey().value(),
            identity.instanceId(),
            meta.versionNumber(),
            variant,
            result.decisions().size(),
            result.hasErrors(),
            evaluationTimeMs
        );

        return new KieEvaluationOutcome(
            meta.engineKey(),
            KieRuntimeIdentity.ENGINE_TYPE,
            meta.versionNumber(),
            identity.instanceId(),
            result.modelNamespace(),
            result.modelName(),
            result.hasErrors(),
            evaluationTimeMs,
            result.outputs(),
            result.decisions(),
            result.messages(),
            decisionId,
            variant.name(),
            enrichment.warnings(),
            mlOutcome.appliedModels()
        );
    }

    private void emitAuditNonBlocking(
        String decisionId,
        String correlationId,
        CompiledKieSnapshotMetadata meta,
        String variant,
        Map<String, Object> rawInput,
        KieEvaluationResult result,
        double evaluationTimeMs
    ) {
        AuditPolicy ap = meta.auditPolicy();
        if (!ap.enabled() || ap.sampleRate() <= 0.0) {
            return;
        }
        if (ap.sampleRate() < 1.0 && ThreadLocalRandom.current().nextDouble() >= ap.sampleRate()) {
            return;
        }
        Map<String, Object> maskedIn = PiiMasker.maskMap(rawInput, ap.maskedFieldSet(), ap.maskingMode(), maskingSalt);
        Map<String, Object> maskedOut = PiiMasker.maskMap(result.outputs(), ap.maskedFieldSet(), ap.maskingMode(), maskingSalt);
        List<Map<String, Object>> trace = includeTrace
            ? result.decisions().stream().map(d -> {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("decisionId", d.decisionId());
                m.put("decisionName", d.decisionName());
                m.put("status", d.status());
                m.put("messages", d.messages());
                return m;
            }).toList()
            : List.of();
        auditDispatcher.enqueue(new DecisionAuditRecord(
            decisionId, correlationId, KieRuntimeIdentity.ENGINE_TYPE, meta.engineKey().value(),
            meta.versionNumber(), variant, identity.instanceId(), !result.hasErrors(), null,
            result.hasErrors(), evaluationTimeMs, maskedIn, maskedOut, trace, Instant.now()
        ));
    }

    @Override
    public KieRuntimeState getInfo() {
        Optional<CompiledKieSnapshot> current = snapshotStore.current();
        long executionsLastMinute = executionRateTracker.countExecutionsLastMinute();
        if (current.isEmpty()) {
            return new KieRuntimeState(
                identity.configuredEngineKey(),
                KieRuntimeIdentity.ENGINE_TYPE,
                identity.instanceId(),
                false,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                identity.startedAt(),
                executionsLastMinute,
                nodeName,
                podNamespace
            );
        }
        CompiledKieSnapshotMetadata meta = current.get().metadata();
        return new KieRuntimeState(
            identity.configuredEngineKey(),
            KieRuntimeIdentity.ENGINE_TYPE,
            identity.instanceId(),
            true,
            meta.versionNumber(),
            meta.checksumSha256(),
            meta.modelNamespace(),
            meta.modelName(),
            meta.decisionNames().size(),
            meta.compilationTimeMs(),
            meta.loadedAt(),
            identity.startedAt(),
            executionsLastMinute,
            nodeName,
            podNamespace
        );
    }
}
