package com.plataformadecisao.runtime.evaluation.application.service;

import com.plataformadecisao.core.evaluation.EvaluationResult;
import com.plataformadecisao.core.evaluation.RuleEvaluator;
import com.plataformadecisao.runtime.evaluation.domain.exception.EngineSnapshotNotLoadedException;
import com.plataformadecisao.runtime.evaluation.domain.model.ActiveRuleSnapshot;
import com.plataformadecisao.runtime.evaluation.domain.model.RuntimeEvaluationOutcome;
import com.plataformadecisao.runtime.evaluation.domain.model.RuntimeIdentity;
import com.plataformadecisao.runtime.evaluation.domain.model.RuntimeState;
import com.plataformadecisao.runtime.evaluation.domain.port.in.EvaluateDecisionUseCase;
import com.plataformadecisao.runtime.evaluation.domain.port.in.GetRuntimeStateUseCase;
import com.plataformadecisao.runtime.evaluation.domain.port.out.ActiveSnapshotStorePort;
import com.plataformadecisao.runtime.evaluation.domain.port.out.RuntimeMetricsPort;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Serviço de aplicação lock-free para avaliação síncrona em memória sem acesso a rede ou MongoDB (RN-008).
 * Por conformidade LGPD, jamais registra payload {@code input} ou {@code output} em log.
 */
public class RuntimeEvaluationService implements EvaluateDecisionUseCase, GetRuntimeStateUseCase {

    private static final Logger log = LoggerFactory.getLogger(RuntimeEvaluationService.class);

    private final RuntimeIdentity identity;
    private final ActiveSnapshotStorePort snapshotStore;
    private final RuleEvaluator ruleEvaluator;
    private final RuntimeMetricsPort metricsPort;

    public RuntimeEvaluationService(
        RuntimeIdentity identity,
        ActiveSnapshotStorePort snapshotStore,
        RuleEvaluator ruleEvaluator,
        RuntimeMetricsPort metricsPort
    ) {
        this.identity = Objects.requireNonNull(identity);
        this.snapshotStore = Objects.requireNonNull(snapshotStore);
        this.ruleEvaluator = Objects.requireNonNull(ruleEvaluator);
        this.metricsPort = Objects.requireNonNull(metricsPort);
    }

    @Override
    public RuntimeEvaluationOutcome evaluate(Map<String, Object> rawInput) {
        ActiveRuleSnapshot snapshot = snapshotStore.current()
            .orElseThrow(() -> new EngineSnapshotNotLoadedException(identity.configuredEngineKey().value()));

        EvaluationResult result = ruleEvaluator.evaluate(
            snapshot.ruleDefinition(),
            snapshot.contract(),
            rawInput
        );
        double evaluationTimeMs = Math.round((result.durationMicros() / 1_000.0) * 1000.0) / 1000.0;

        metricsPort.recordEvaluation(
            identity.configuredEngineKey().value(),
            result.matched(),
            result.fallbackApplied(),
            result.durationMicros()
        );
        log.info(
            "Decisão avaliada: engineKey={}, instanceId={}, ruleVersion={}, matched={}, fallbackApplied={}, appliedRuleId={}, evaluationTimeMs={}",
            identity.configuredEngineKey().value(),
            identity.instanceId(),
            snapshot.versionNumber(),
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
            identity.instanceId()
        );
    }

    @Override
    public RuntimeState getState() {
        Optional<ActiveRuleSnapshot> current = snapshotStore.current();
        if (current.isEmpty()) {
            return new RuntimeState(
                identity.configuredEngineKey(),
                identity.instanceId(),
                false,
                null,
                null,
                null,
                identity.startedAt()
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
            identity.startedAt()
        );
    }
}
