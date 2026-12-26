package com.plataformadecisao.controlplane.sandbox.application.service;

import com.plataformadecisao.controlplane.engine.domain.exception.EngineNotFoundException;
import com.plataformadecisao.controlplane.engine.domain.model.DecisionEngine;
import com.plataformadecisao.controlplane.engine.domain.port.out.EngineRepositoryPort;
import com.plataformadecisao.controlplane.ruleset.domain.exception.RuleDraftNotFoundException;
import com.plataformadecisao.controlplane.ruleset.domain.model.RuleDraft;
import com.plataformadecisao.controlplane.ruleset.domain.port.out.RuleDraftRepositoryPort;
import com.plataformadecisao.controlplane.sandbox.domain.exception.PublishedSnapshotNotFoundException;
import com.plataformadecisao.controlplane.sandbox.domain.model.PublishedRuleSnapshot;
import com.plataformadecisao.controlplane.sandbox.domain.model.SimulationCommand;
import com.plataformadecisao.controlplane.sandbox.domain.model.SimulationOutcome;
import com.plataformadecisao.controlplane.sandbox.domain.model.SimulationTarget;
import com.plataformadecisao.controlplane.sandbox.domain.port.in.SimulateRuleUseCase;
import com.plataformadecisao.controlplane.sandbox.domain.port.out.PublishedSnapshotReaderPort;
import com.plataformadecisao.controlplane.sandbox.domain.port.out.SandboxMlExecutorPort;
import com.plataformadecisao.controlplane.sandbox.domain.port.out.SandboxMlExecutorPort.SandboxMlExecutionResult;
import com.plataformadecisao.core.engine.EngineKey;
import com.plataformadecisao.core.evaluation.EvaluationResult;
import com.plataformadecisao.core.evaluation.RuleEvaluator;
import com.plataformadecisao.core.rule.DecisionTableDefinition;
import com.plataformadecisao.core.rule.RuleContractValidator;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Serviço de aplicação que executa simulações stateless e read-only no Sandbox (CA-03).
 */
public class SandboxSimulationService implements SimulateRuleUseCase {

    private static final Logger log = LoggerFactory.getLogger(SandboxSimulationService.class);

    private final EngineRepositoryPort engineRepository;
    private final RuleDraftRepositoryPort draftRepository;
    private final PublishedSnapshotReaderPort snapshotReader;
    private final RuleEvaluator ruleEvaluator;
    private final SandboxMlExecutorPort mlExecutor;

    public SandboxSimulationService(
        EngineRepositoryPort engineRepository,
        RuleDraftRepositoryPort draftRepository,
        PublishedSnapshotReaderPort snapshotReader,
        RuleEvaluator ruleEvaluator
    ) {
        this(engineRepository, draftRepository, snapshotReader, ruleEvaluator, SandboxMlExecutorPort.NOOP);
    }

    public SandboxSimulationService(
        EngineRepositoryPort engineRepository,
        RuleDraftRepositoryPort draftRepository,
        PublishedSnapshotReaderPort snapshotReader,
        RuleEvaluator ruleEvaluator,
        SandboxMlExecutorPort mlExecutor
    ) {
        this.engineRepository = Objects.requireNonNull(engineRepository);
        this.draftRepository = Objects.requireNonNull(draftRepository);
        this.snapshotReader = Objects.requireNonNull(snapshotReader);
        this.ruleEvaluator = Objects.requireNonNull(ruleEvaluator);
        this.mlExecutor = mlExecutor == null ? SandboxMlExecutorPort.NOOP : mlExecutor;
    }

    @Override
    public SimulationOutcome simulate(SimulationCommand command) {
        Objects.requireNonNull(command, "SimulationCommand não pode ser nulo.");
        EngineKey key = new EngineKey(command.engineKey());
        SimulationTarget target = command.target() == null ? SimulationTarget.DRAFT : command.target();

        DecisionEngine engine = engineRepository.findByEngineKey(key)
            .orElseThrow(() -> new EngineNotFoundException(key.value()));

        return switch (target) {
            case DRAFT -> simulateDraft(engine, command);
            case PUBLISHED -> simulatePublished(key, command);
        };
    }

    private SimulationOutcome simulateDraft(DecisionEngine engine, SimulationCommand command) {
        String keyValue = engine.engineKey().value();
        RuleDraft draft = draftRepository.findByEngineKey(engine.engineKey())
            .orElseThrow(() -> new RuleDraftNotFoundException(keyValue));

        DecisionTableDefinition validatedTable = RuleContractValidator.validateAndNormalize(
            draft.ruleDefinition(),
            engine.contract()
        );
        SandboxMlExecutionResult mlRes = mlExecutor.executeBindings(keyValue, command.input());
        EvaluationResult result = ruleEvaluator.evaluate(validatedTable, engine.contract(), mlRes.enrichedInput());

        logExecution(keyValue, SimulationTarget.DRAFT, null, result);
        return new SimulationOutcome(keyValue, SimulationTarget.DRAFT, null, result, mlRes.appliedModels());
    }

    private SimulationOutcome simulatePublished(EngineKey key, SimulationCommand command) {
        Integer versionNumber = command.versionNumber();
        PublishedRuleSnapshot snapshot = (versionNumber != null
            ? snapshotReader.findByEngineKeyAndVersion(key, versionNumber)
            : snapshotReader.findLatestByEngineKey(key))
            .orElseThrow(() -> new PublishedSnapshotNotFoundException(key.value(), versionNumber));

        SandboxMlExecutionResult mlRes = mlExecutor.executeBindings(key.value(), command.input());
        EvaluationResult result = ruleEvaluator.evaluate(
            snapshot.ruleDefinition(),
            snapshot.contractSnapshot(),
            mlRes.enrichedInput()
        );

        logExecution(key.value(), SimulationTarget.PUBLISHED, snapshot.versionNumber(), result);
        return new SimulationOutcome(
            key.value(),
            SimulationTarget.PUBLISHED,
            snapshot.versionNumber(),
            result,
            mlRes.appliedModels()
        );
    }

    private static void logExecution(
        String engineKey,
        SimulationTarget target,
        Integer ruleVersion,
        EvaluationResult result
    ) {
        // LGPD: registra apenas metadados da execução sem expor literais de input/output
        double timeMs = result.durationMicros() / 1_000.0;
        log.info(
            "Simulação Sandbox executada: engineKey={}, target={}, ruleVersion={}, matched={}, appliedRuleId={}, evaluationTimeMs={}",
            engineKey,
            target,
            ruleVersion,
            result.matched(),
            result.appliedRuleId(),
            timeMs
        );
    }
}
