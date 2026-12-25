package com.plataformadecisao.controlplane.experiment.adapter.out.engine;

import com.plataformadecisao.controlplane.engine.domain.port.out.EngineRepositoryPort;
import com.plataformadecisao.controlplane.experiment.application.service.ExperimentManagementService;
import com.plataformadecisao.controlplane.experiment.domain.port.out.ExperimentEnginePort;
import com.plataformadecisao.controlplane.kiedmn.application.service.KieDmnPublicationOutboxRelay;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieDmnPublishedSnapshotNotFoundException;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnSnapshot;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KiePublicationDispatch;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieDmnSnapshotRepositoryPort;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieEngineRepositoryPort;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieEngineVersionSequencePort;
import com.plataformadecisao.controlplane.publication.application.service.RulePublicationOutboxRelay;
import com.plataformadecisao.controlplane.publication.domain.model.PublicationDispatch;
import com.plataformadecisao.controlplane.publication.domain.model.RuleSnapshot;
import com.plataformadecisao.controlplane.publication.domain.port.out.EngineVersionSequencePort;
import com.plataformadecisao.controlplane.publication.domain.port.out.RuleSnapshotRepositoryPort;
import com.plataformadecisao.controlplane.sandbox.domain.exception.PublishedSnapshotNotFoundException;
import com.plataformadecisao.core.engine.EngineKey;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Promove a versão {@code challengerVersion} gerando um novo snapshot imutável {@code vN+1}
 * (preservando checksum e CAS monotônico nos runtimes — RN-006, RN-019, RN-023).
 */
@Component
public class ControlPlaneExperimentEngineAdapter implements ExperimentEnginePort {

    private final EngineRepositoryPort engineRepository;
    private final RuleSnapshotRepositoryPort ruleSnapshotRepository;
    private final EngineVersionSequencePort ruleSequencePort;
    private final RulePublicationOutboxRelay ruleOutboxRelay;

    private final KieEngineRepositoryPort kieEngineRepository;
    private final KieDmnSnapshotRepositoryPort kieSnapshotRepository;
    private final KieEngineVersionSequencePort kieSequencePort;
    private final KieDmnPublicationOutboxRelay kieOutboxRelay;

    private final Clock clock;

    public ControlPlaneExperimentEngineAdapter(
        EngineRepositoryPort engineRepository,
        RuleSnapshotRepositoryPort ruleSnapshotRepository,
        EngineVersionSequencePort ruleSequencePort,
        RulePublicationOutboxRelay ruleOutboxRelay,
        KieEngineRepositoryPort kieEngineRepository,
        KieDmnSnapshotRepositoryPort kieSnapshotRepository,
        KieEngineVersionSequencePort kieSequencePort,
        KieDmnPublicationOutboxRelay kieOutboxRelay,
        Clock clock
    ) {
        this.engineRepository = engineRepository;
        this.ruleSnapshotRepository = ruleSnapshotRepository;
        this.ruleSequencePort = ruleSequencePort;
        this.ruleOutboxRelay = ruleOutboxRelay;
        this.kieEngineRepository = kieEngineRepository;
        this.kieSnapshotRepository = kieSnapshotRepository;
        this.kieSequencePort = kieSequencePort;
        this.kieOutboxRelay = kieOutboxRelay;
        this.clock = clock;
    }

    @Override
    public boolean engineExists(String engineType, String engineKey) {
        EngineKey key = new EngineKey(engineKey);
        return ExperimentManagementService.ENGINE_TYPE_KIE.equals(engineType)
            ? kieEngineRepository.existsByEngineKey(key)
            : engineRepository.existsByEngineKey(key);
    }

    @Override
    public boolean versionExists(String engineType, String engineKey, int versionNumber) {
        EngineKey key = new EngineKey(engineKey);
        return ExperimentManagementService.ENGINE_TYPE_KIE.equals(engineType)
            ? kieSnapshotRepository.findByEngineKeyAndVersion(key, versionNumber).isPresent()
            : ruleSnapshotRepository.findByEngineKeyAndVersion(key, versionNumber).isPresent();
    }

    @Override
    public boolean isFourEyesRequired(String engineType, String engineKey) {
        EngineKey key = new EngineKey(engineKey);
        if (ExperimentManagementService.ENGINE_TYPE_KIE.equals(engineType)) {
            return kieEngineRepository.findByEngineKey(key)
                .map(e -> e.policies().governancePolicy().fourEyesRequired())
                .orElse(false);
        }
        return engineRepository.findByEngineKey(key)
            .map(e -> e.policies().governancePolicy().fourEyesRequired())
            .orElse(false);
    }

    @Override
    public int promoteVersion(
        String engineType,
        String engineKey,
        int challengerVersion,
        String experimentId,
        String reason,
        String actorId,
        String approvedBy,
        String correlationId
    ) {
        EngineKey key = new EngineKey(engineKey);
        Instant now = Instant.now(clock);
        String releaseNotes = (reason == null || reason.isBlank())
            ? "Promoção do experimento " + experimentId + " (challenger v" + challengerVersion + ")"
            : reason.trim();

        if (ExperimentManagementService.ENGINE_TYPE_KIE.equals(engineType)) {
            Integer latest = kieEngineRepository.findByEngineKey(key)
                .map(e -> e.latestPublishedVersion()).orElse(null);
            KieDmnSnapshot target = kieSnapshotRepository.findByEngineKeyAndVersion(key, challengerVersion)
                .orElseThrow(() -> new KieDmnPublishedSnapshotNotFoundException(engineKey, challengerVersion));
            int nextVersion = kieSequencePort.allocateNextVersionAndMarkPublished(key, now);
            Integer rollbackOf = (latest != null && challengerVersion < latest) ? challengerVersion : null;
            KieDmnSnapshot promoted = new KieDmnSnapshot(
                UUID.randomUUID().toString(),
                key,
                nextVersion,
                target.dmnXml(),
                target.modelSummary(),
                target.xmlSizeBytes(),
                target.checksumSha256(),
                releaseNotes,
                KiePublicationDispatch.pending(UUID.randomUUID().toString()),
                actorId,
                now,
                rollbackOf,
                rollbackOf != null ? releaseNotes : null,
                target.staticAnalysisSummary(),
                approvedBy,
                target.auditPolicy(),
                experimentId
            );
            KieDmnSnapshot saved = kieSnapshotRepository.save(promoted);
            kieOutboxRelay.dispatchImmediate(saved, correlationId);
            return saved.versionNumber();
        }

        Integer latest = engineRepository.findByEngineKey(key)
            .map(e -> e.latestPublishedVersion()).orElse(null);
        RuleSnapshot target = ruleSnapshotRepository.findByEngineKeyAndVersion(key, challengerVersion)
            .orElseThrow(() -> new PublishedSnapshotNotFoundException(engineKey, challengerVersion));
        int nextVersion = ruleSequencePort.allocateNextVersionAndMarkPublished(key, now);
        Integer rollbackOf = (latest != null && challengerVersion < latest) ? challengerVersion : null;
        RuleSnapshot promoted = new RuleSnapshot(
            UUID.randomUUID().toString(),
            key,
            nextVersion,
            target.contractSnapshot(),
            target.ruleDefinition(),
            target.checksumSha256(),
            releaseNotes,
            PublicationDispatch.pending(UUID.randomUUID().toString()),
            actorId,
            now,
            rollbackOf,
            rollbackOf != null ? releaseNotes : null,
            target.staticAnalysisSummary(),
            approvedBy,
            target.auditPolicy(),
            experimentId
        );
        RuleSnapshot saved = ruleSnapshotRepository.save(promoted);
        ruleOutboxRelay.dispatchImmediate(saved, correlationId);
        return saved.versionNumber();
    }
}
