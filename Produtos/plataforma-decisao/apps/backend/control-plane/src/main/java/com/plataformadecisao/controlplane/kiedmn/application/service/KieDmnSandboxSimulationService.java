package com.plataformadecisao.controlplane.kiedmn.application.service;

import com.plataformadecisao.controlplane.kiedmn.domain.exception.InvalidKieEngineMetadataException;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieDmnDraftNotFoundException;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieDmnPublishedSnapshotNotFoundException;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieEngineNotFoundException;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnDraft;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnEvaluationResult;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnSimulationCommand;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnSimulationOutcome;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieSimulationTarget;
import com.plataformadecisao.controlplane.kiedmn.domain.model.PublishedKieDmnSnapshot;
import com.plataformadecisao.controlplane.kiedmn.domain.port.in.SimulateKieDmnUseCase;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieDmnDraftRepositoryPort;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieDmnEvaluatorPort;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieEngineRepositoryPort;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KiePublishedSnapshotReaderPort;
import com.plataformadecisao.core.engine.EngineKey;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Serviço de aplicação para simulação stateless e read-only de modelos Apache KIE DMN
 * no Sandbox do Portal (US-011).
 */
public class KieDmnSandboxSimulationService implements SimulateKieDmnUseCase {

    private static final Logger log = LoggerFactory.getLogger(KieDmnSandboxSimulationService.class);

    private final KieEngineRepositoryPort engineRepository;
    private final KieDmnDraftRepositoryPort draftRepository;
    private final KiePublishedSnapshotReaderPort snapshotReader;
    private final KieDmnEvaluatorPort evaluatorPort;

    public KieDmnSandboxSimulationService(
        KieEngineRepositoryPort engineRepository,
        KieDmnDraftRepositoryPort draftRepository,
        KiePublishedSnapshotReaderPort snapshotReader,
        KieDmnEvaluatorPort evaluatorPort
    ) {
        this.engineRepository = Objects.requireNonNull(engineRepository);
        this.draftRepository = Objects.requireNonNull(draftRepository);
        this.snapshotReader = Objects.requireNonNull(snapshotReader);
        this.evaluatorPort = Objects.requireNonNull(evaluatorPort);
    }

    @Override
    public KieDmnSimulationOutcome simulate(KieDmnSimulationCommand command) {
        Objects.requireNonNull(command, "KieDmnSimulationCommand não pode ser nulo.");
        EngineKey key = new EngineKey(command.engineKey());
        KieSimulationTarget target = command.target() == null ? KieSimulationTarget.DRAFT : command.target();

        engineRepository.findByEngineKey(key)
            .orElseThrow(() -> new KieEngineNotFoundException(key.value()));

        return switch (target) {
            case DRAFT -> simulateDraft(key, command);
            case PUBLISHED -> simulatePublished(key, command);
        };
    }

    private KieDmnSimulationOutcome simulateDraft(EngineKey key, KieDmnSimulationCommand command) {
        KieDmnDraft draft = draftRepository.findByEngineKey(key)
            .orElseThrow(() -> new KieDmnDraftNotFoundException(key.value()));

        KieDmnEvaluationResult result = evaluatorPort.evaluate(
            draft.dmnXml(),
            command.input(),
            command.decisionNames()
        );
        logSimulation(key.value(), KieSimulationTarget.DRAFT, null, result);
        return new KieDmnSimulationOutcome(key.value(), KieSimulationTarget.DRAFT, null, result);
    }

    private KieDmnSimulationOutcome simulatePublished(EngineKey key, KieDmnSimulationCommand command) {
        Integer versionNumber = command.versionNumber();
        if (versionNumber != null && versionNumber <= 0) {
            throw new InvalidKieEngineMetadataException(
                "versionNumber",
                "versionNumber deve ser maior que zero quando informado."
            );
        }

        PublishedKieDmnSnapshot snapshot = (versionNumber != null
            ? snapshotReader.findByEngineKeyAndVersion(key, versionNumber)
            : snapshotReader.findLatestByEngineKey(key))
            .orElseThrow(() -> new KieDmnPublishedSnapshotNotFoundException(key.value(), versionNumber));

        KieDmnEvaluationResult result = evaluatorPort.evaluate(
            snapshot.dmnXml(),
            command.input(),
            command.decisionNames()
        );
        logSimulation(key.value(), KieSimulationTarget.PUBLISHED, snapshot.versionNumber(), result);
        return new KieDmnSimulationOutcome(
            key.value(),
            KieSimulationTarget.PUBLISHED,
            snapshot.versionNumber(),
            result
        );
    }

    private static void logSimulation(
        String engineKey,
        KieSimulationTarget target,
        Integer ruleVersion,
        KieDmnEvaluationResult result
    ) {
        // LGPD: registra somente metadados da execução sem expor literais de input/outputs
        double timeMs = result.durationMicros() / 1_000.0;
        log.info(
            "Simulação Sandbox DMN concluída: engineKey={}, target={}, ruleVersion={}, decisionsCount={}, hasErrors={}, evaluationTimeMs={}",
            engineKey,
            target,
            ruleVersion,
            result.decisions().size(),
            result.hasErrors(),
            timeMs
        );
    }
}
