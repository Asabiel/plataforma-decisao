package com.plataformadecisao.runtime.evaluation.application.service;

import com.plataformadecisao.core.audit.AuditPolicy;
import com.plataformadecisao.core.audit.DecisionAuditRecord;
import com.plataformadecisao.core.audit.PiiMasker;
import com.plataformadecisao.core.enrichment.EnrichmentOutcome;
import com.plataformadecisao.runtime.enrichment.application.service.EnrichmentService;
import com.plataformadecisao.runtime.ml.application.service.MlModelExecutionService;
import com.plataformadecisao.core.evaluation.EvaluationResult;
import com.plataformadecisao.core.evaluation.RuleEvaluator;
import com.plataformadecisao.core.experiment.DecisionVariant;
import com.plataformadecisao.core.experiment.DeterministicTrafficSplitter;
import com.plataformadecisao.core.experiment.ExperimentMode;
import com.plataformadecisao.core.experiment.ExperimentPolicy;
import com.plataformadecisao.core.experiment.ExperimentStatus;
import com.plataformadecisao.runtime.evaluation.domain.exception.EngineSnapshotNotLoadedException;
import com.plataformadecisao.runtime.evaluation.domain.model.ActiveExperimentSlot;
import com.plataformadecisao.runtime.evaluation.domain.model.ActiveRuleSnapshot;
import com.plataformadecisao.runtime.evaluation.domain.model.RuntimeEvaluationOutcome;
import com.plataformadecisao.runtime.evaluation.domain.model.RuntimeIdentity;
import com.plataformadecisao.runtime.evaluation.domain.model.RuntimeState;
import com.plataformadecisao.runtime.evaluation.domain.port.in.EvaluateDecisionUseCase;
import com.plataformadecisao.runtime.evaluation.domain.port.in.GetRuntimeStateUseCase;
import com.plataformadecisao.runtime.evaluation.domain.port.out.ActiveSnapshotStorePort;
import com.plataformadecisao.runtime.evaluation.domain.port.out.AuditEventDispatcherPort;
import com.plataformadecisao.runtime.evaluation.domain.port.out.ExecutionRateTrackerPort;
import com.plataformadecisao.runtime.evaluation.domain.port.out.ExperimentSlotStorePort;
import com.plataformadecisao.runtime.evaluation.domain.port.out.RuntimeMetricsPort;
import com.plataformadecisao.runtime.evaluation.domain.port.out.ShadowEvaluationDispatcherPort;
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
 * Serviço de aplicação lock-free para avaliação síncrona em memória sem acesso a rede ou MongoDB (RN-008).
 * Suporta Shadow Mode / Champion-Challenger (RN-023) e trilha de auditoria LGPD não-bloqueante (RN-025).
 */
public class RuntimeEvaluationService implements EvaluateDecisionUseCase, GetRuntimeStateUseCase {

    private static final Logger log = LoggerFactory.getLogger(RuntimeEvaluationService.class);

    private final RuntimeIdentity identity;
    private final ActiveSnapshotStorePort snapshotStore;
    private final RuleEvaluator ruleEvaluator;
    private final RuntimeMetricsPort metricsPort;
    private final ExecutionRateTrackerPort executionRateTracker;
    private final String nodeName;
    private final String podNamespace;
    private ExperimentSlotStorePort experimentSlotStore = ExperimentSlotStorePort.NOOP;
    private ShadowEvaluationDispatcherPort shadowDispatcher = ShadowEvaluationDispatcherPort.NOOP;
    private AuditEventDispatcherPort auditDispatcher = AuditEventDispatcherPort.NOOP;
    private String maskingSalt = "";
    private boolean includeTrace = true;
    private EnrichmentService enrichmentService = EnrichmentService.NOOP;
    private MlModelExecutionService mlModelService = MlModelExecutionService.NOOP;

    public RuntimeEvaluationService(
        RuntimeIdentity identity,
        ActiveSnapshotStorePort snapshotStore,
        RuleEvaluator ruleEvaluator,
        RuntimeMetricsPort metricsPort
    ) {
        this(identity, snapshotStore, ruleEvaluator, metricsPort, ExecutionRateTrackerPort.NOOP, null, null);
    }

    public RuntimeEvaluationService(
        RuntimeIdentity identity,
        ActiveSnapshotStorePort snapshotStore,
        RuleEvaluator ruleEvaluator,
        RuntimeMetricsPort metricsPort,
        ExecutionRateTrackerPort executionRateTracker,
        String nodeName,
        String podNamespace
    ) {
        this.identity = Objects.requireNonNull(identity);
        this.snapshotStore = Objects.requireNonNull(snapshotStore);
        this.ruleEvaluator = Objects.requireNonNull(ruleEvaluator);
        this.metricsPort = Objects.requireNonNull(metricsPort);
        this.executionRateTracker = Objects.requireNonNull(executionRateTracker);
        this.nodeName = (nodeName == null || nodeName.isBlank()) ? null : nodeName.trim();
        this.podNamespace = (podNamespace == null || podNamespace.isBlank()) ? null : podNamespace.trim();
    }

    public void configureOnda2(
        ExperimentSlotStorePort experimentSlotStore,
        ShadowEvaluationDispatcherPort shadowDispatcher,
        AuditEventDispatcherPort auditDispatcher,
        String maskingSalt,
        boolean includeTrace
    ) {
        this.experimentSlotStore = experimentSlotStore == null ? ExperimentSlotStorePort.NOOP : experimentSlotStore;
        this.shadowDispatcher = shadowDispatcher == null ? ShadowEvaluationDispatcherPort.NOOP : shadowDispatcher;
        this.auditDispatcher = auditDispatcher == null ? AuditEventDispatcherPort.NOOP : auditDispatcher;
        this.maskingSalt = maskingSalt == null ? "" : maskingSalt;
        this.includeTrace = includeTrace;
    }

    public void configureEnrichment(EnrichmentService enrichmentService) {
        this.enrichmentService = enrichmentService == null ? EnrichmentService.NOOP : enrichmentService;
    }

    public void configureMlModels(MlModelExecutionService mlModelService) {
        this.mlModelService = mlModelService == null ? MlModelExecutionService.NOOP : mlModelService;
    }

    @Override
    public RuntimeEvaluationOutcome evaluate(Map<String, Object> rawInput) {
        return evaluate(rawInput, null, null);
    }

    @Override
    public RuntimeEvaluationOutcome evaluate(Map<String, Object> rawInput, String routingKey, String correlationId) {
        String decisionId = UUID.randomUUID().toString();
        Optional<ActiveExperimentSlot> activeSlotOpt = experimentSlotStore.activeSlot()
            .filter(s -> s.policy().status() == ExperimentStatus.ACTIVE);

        ActiveRuleSnapshot snapshot;
        DecisionVariant variant = DecisionVariant.CHAMPION;
        ActiveExperimentSlot shadowSlot = null;

        if (activeSlotOpt.isPresent()) {
            ActiveExperimentSlot slot = activeSlotOpt.get();
            ExperimentPolicy policy = slot.policy();
            if (policy.mode() == ExperimentMode.SHADOW) {
                snapshot = slot.championSnapshot();
                shadowSlot = slot;
            } else {
                variant = DeterministicTrafficSplitter.selectVariant(policy, routingKey, rawInput, correlationId);
                snapshot = variant == DecisionVariant.CHALLENGER ? slot.challengerSnapshot() : slot.championSnapshot();
            }
        } else {
            snapshot = snapshotStore.current()
                .orElseThrow(() -> new EngineSnapshotNotLoadedException(identity.configuredEngineKey().value()));
        }

        EnrichmentOutcome enrichment = enrichmentService.enrich(rawInput);
        MlModelExecutionService.MlExecutionOutcome mlOutcome = mlModelService.execute(enrichment.enrichedInput());
        Map<String, Object> effectiveInput = mlOutcome.enrichedInput();

        EvaluationResult result = ruleEvaluator.evaluate(
            snapshot.ruleDefinition(),
            snapshot.contract(),
            effectiveInput
        );
        double evaluationTimeMs = Math.round((result.durationMicros() / 1_000.0) * 1000.0) / 1000.0;
        executionRateTracker.recordExecution();

        metricsPort.recordEvaluation(
            identity.configuredEngineKey().value(),
            result.matched(),
            result.fallbackApplied(),
            result.durationMicros()
        );

        if (shadowSlot != null) {
            shadowDispatcher.dispatch(
                shadowSlot.policy(),
                shadowSlot.championSnapshot(),
                shadowSlot.challengerSnapshot(),
                effectiveInput,
                decisionId,
                result.output(),
                result.matched(),
                result.appliedRuleId(),
                evaluationTimeMs
            );
        }

        emitAuditNonBlocking(decisionId, correlationId, snapshot, variant.name(), effectiveInput, result, evaluationTimeMs);

        log.info(
            "Decisão avaliada: decisionId={}, engineKey={}, instanceId={}, ruleVersion={}, variant={}, matched={}, fallbackApplied={}, appliedRuleId={}, evaluationTimeMs={}",
            decisionId,
            identity.configuredEngineKey().value(),
            identity.instanceId(),
            snapshot.versionNumber(),
            variant,
            result.matched(),
            result.fallbackApplied(),
            result.appliedRuleId(),
            evaluationTimeMs
        );

        return new RuntimeEvaluationOutcome(
            snapshot.engineKey(),
            snapshot.versionNumber(),
            result.matched(),
            result.fallbackApplied(),
            result.appliedRuleId(),
            result.output(),
            evaluationTimeMs,
            identity.instanceId(),
            decisionId,
            variant.name(),
            enrichment.warnings(),
            mlOutcome.appliedModels()
        );
    }

    private void emitAuditNonBlocking(
        String decisionId,
        String correlationId,
        ActiveRuleSnapshot snapshot,
        String variant,
        Map<String, Object> rawInput,
        EvaluationResult result,
        double evaluationTimeMs
    ) {
        AuditPolicy ap = snapshot.auditPolicy();
        if (!ap.enabled() || ap.sampleRate() <= 0.0) {
            return;
        }
        if (ap.sampleRate() < 1.0 && ThreadLocalRandom.current().nextDouble() >= ap.sampleRate()) {
            return;
        }
        Map<String, Object> maskedIn = PiiMasker.maskMap(rawInput, ap.maskedFieldSet(), ap.maskingMode(), maskingSalt);
        Map<String, Object> maskedOut = PiiMasker.maskMap(result.output(), ap.maskedFieldSet(), ap.maskingMode(), maskingSalt);
        List<Map<String, Object>> trace = includeTrace
            ? result.evaluatedRules().stream().map(rt -> {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("ruleId", rt.ruleId());
                m.put("order", rt.order());
                m.put("priority", rt.priority());
                m.put("status", rt.status().name());
                m.put("conditions", rt.conditionResults());
                return m;
            }).toList()
            : List.of();
        auditDispatcher.enqueue(new DecisionAuditRecord(
            decisionId, correlationId, "NATIVE", snapshot.engineKey().value(), snapshot.versionNumber(),
            variant, identity.instanceId(), result.matched(), result.appliedRuleId(), false,
            evaluationTimeMs, maskedIn, maskedOut, trace, Instant.now()
        ));
    }

    @Override
    public RuntimeState getState() {
        Optional<ActiveRuleSnapshot> current = snapshotStore.current();
        long executionsLastMinute = executionRateTracker.countExecutionsLastMinute();
        if (current.isEmpty()) {
            return new RuntimeState(
                identity.configuredEngineKey(),
                identity.instanceId(),
                false,
                null,
                null,
                null,
                identity.startedAt(),
                executionsLastMinute,
                nodeName,
                podNamespace
            );
        }
        ActiveRuleSnapshot snapshot = current.get();
        return new RuntimeState(
            identity.configuredEngineKey(),
            identity.instanceId(),
            true,
            snapshot.versionNumber(),
            snapshot.checksumSha256(),
            snapshot.loadedAt(),
            identity.startedAt(),
            executionsLastMinute,
            nodeName,
            podNamespace
        );
    }
}
