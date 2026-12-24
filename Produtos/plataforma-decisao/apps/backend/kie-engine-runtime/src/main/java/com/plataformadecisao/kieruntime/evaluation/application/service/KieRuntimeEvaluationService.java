package com.plataformadecisao.kieruntime.evaluation.application.service;

import com.plataformadecisao.kieruntime.evaluation.domain.exception.KieEngineNotReadyException;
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
import com.plataformadecisao.kieruntime.evaluation.domain.port.out.KieExecutionRateTrackerPort;
import com.plataformadecisao.kieruntime.evaluation.domain.port.out.KieRuntimeMetricsPort;
import java.util.Objects;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Serviço de aplicação lock-free para avaliação síncrona DMN sobre modelo já pré-compilado (RN-008, RN-015).
 * Por conformidade LGPD, jamais registra valores de {@code input} ou {@code outputs} em log.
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

    @Override
    public KieEvaluationOutcome evaluate(KieEvaluationCommand command) {
        Objects.requireNonNull(command, "KieEvaluationCommand é obrigatório.");
        CompiledKieSnapshot snapshot = snapshotStore.current()
            .orElseThrow(() -> new KieEngineNotReadyException(identity.configuredEngineKey().value()));

        KieEvaluationResult result = evaluatorPort.evaluate(snapshot, command.input(), command.decisionNames());
        double evaluationTimeMs = Math.round((result.durationMicros() / 1_000.0) * 1000.0) / 1000.0;
        executionRateTracker.recordExecution();
        CompiledKieSnapshotMetadata meta = snapshot.metadata();

        metricsPort.recordEvaluation(
            identity.configuredEngineKey().value(),
            result.hasErrors(),
            result.durationMicros()
        );
        log.info(
            "Decisão DMN avaliada: engineKey={}, instanceId={}, ruleVersion={}, decisionCount={}, hasErrors={}, evaluationTimeMs={}",
            identity.configuredEngineKey().value(),
            identity.instanceId(),
            meta.versionNumber(),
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
            result.messages()
        );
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
