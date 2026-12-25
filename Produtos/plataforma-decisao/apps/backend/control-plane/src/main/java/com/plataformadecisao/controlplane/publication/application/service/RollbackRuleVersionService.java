package com.plataformadecisao.controlplane.publication.application.service;

import com.plataformadecisao.controlplane.engine.domain.exception.EngineConcurrencyException;
import com.plataformadecisao.controlplane.engine.domain.exception.EngineNotFoundException;
import com.plataformadecisao.controlplane.engine.domain.exception.InvalidEngineMetadataException;
import com.plataformadecisao.controlplane.engine.domain.model.DecisionEngine;
import com.plataformadecisao.controlplane.engine.domain.port.out.EngineRepositoryPort;
import com.plataformadecisao.controlplane.experiment.domain.exception.ExperimentExceptions.ActiveExperimentConflictException;
import com.plataformadecisao.controlplane.experiment.domain.port.out.ActiveExperimentCheckPort;
import com.plataformadecisao.controlplane.publication.domain.exception.IdempotencyConflictException;
import com.plataformadecisao.controlplane.publication.domain.exception.RollbackSameVersionException;
import com.plataformadecisao.controlplane.publication.domain.model.IdempotencyRecord;
import com.plataformadecisao.controlplane.publication.domain.model.PublicationDispatch;
import com.plataformadecisao.controlplane.publication.domain.model.PublishRuleResult;
import com.plataformadecisao.controlplane.publication.domain.model.RuleSnapshot;
import com.plataformadecisao.controlplane.publication.domain.port.out.EngineVersionSequencePort;
import com.plataformadecisao.controlplane.publication.domain.port.out.IdempotencyStorePort;
import com.plataformadecisao.controlplane.publication.domain.port.out.RuleSnapshotRepositoryPort;
import com.plataformadecisao.controlplane.sandbox.domain.exception.PublishedSnapshotNotFoundException;
import com.plataformadecisao.core.engine.EngineKey;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * Executa rollback imutável (vN+1) para motores nativos preservando RN-006 e CAS monotônico (US-018, RN-019).
 */
public class RollbackRuleVersionService {

    private static final HexFormat HEX = HexFormat.of();

    private final EngineRepositoryPort engineRepository;
    private final RuleSnapshotRepositoryPort snapshotRepository;
    private final EngineVersionSequencePort versionSequencePort;
    private final IdempotencyStorePort idempotencyStore;
    private final RulePublicationOutboxRelay outboxRelay;
    private final Clock clock;
    private final Supplier<String> idGenerator;
    private ActiveExperimentCheckPort activeExperimentCheck = ActiveExperimentCheckPort.NOOP;

    public RollbackRuleVersionService(
        EngineRepositoryPort engineRepository,
        RuleSnapshotRepositoryPort snapshotRepository,
        EngineVersionSequencePort versionSequencePort,
        IdempotencyStorePort idempotencyStore,
        RulePublicationOutboxRelay outboxRelay,
        Clock clock,
        Supplier<String> idGenerator
    ) {
        this.engineRepository = Objects.requireNonNull(engineRepository);
        this.snapshotRepository = Objects.requireNonNull(snapshotRepository);
        this.versionSequencePort = Objects.requireNonNull(versionSequencePort);
        this.idempotencyStore = Objects.requireNonNull(idempotencyStore);
        this.outboxRelay = Objects.requireNonNull(outboxRelay);
        this.clock = Objects.requireNonNull(clock);
        this.idGenerator = Objects.requireNonNull(idGenerator);
    }

    public void setActiveExperimentCheck(ActiveExperimentCheckPort activeExperimentCheck) {
        this.activeExperimentCheck = activeExperimentCheck == null ? ActiveExperimentCheckPort.NOOP : activeExperimentCheck;
    }

    public PublishRuleResult rollback(
        String engineKey,
        int targetVersion,
        String reason,
        Integer expectedLatestVersion,
        String idempotencyKey,
        String actorId,
        String approvedBy,
        String correlationId
    ) {
        EngineKey key = new EngineKey(engineKey);
        String cleanReason = validateReason(reason);
        if (targetVersion < 1) {
            throw new InvalidEngineMetadataException("versionNumber", "Versão alvo do rollback deve ser >= 1.");
        }

        String idempotencyId = (idempotencyKey != null && !idempotencyKey.isBlank())
            ? key.value() + ":ROLLBACK:" + idempotencyKey.trim()
            : null;
        String requestHash = hash("ROLLBACK|" + key.value() + "|" + targetVersion + "|" + cleanReason);

        if (idempotencyId != null) {
            Optional<IdempotencyRecord> existing = idempotencyStore.findById(idempotencyId);
            if (existing.isPresent()) {
                IdempotencyRecord rec = existing.get();
                if (!Objects.equals(rec.requestHash(), requestHash)) {
                    throw new IdempotencyConflictException(key.value(), idempotencyKey);
                }
                RuleSnapshot replayed = snapshotRepository.findById(rec.snapshotId())
                    .orElseThrow(() -> new PublishedSnapshotNotFoundException(key.value(), rec.versionNumber()));
                return new PublishRuleResult(replayed, true);
            }
        }

        DecisionEngine engine = engineRepository.findByEngineKey(key)
            .orElseThrow(() -> new EngineNotFoundException(key.value()));
        if (activeExperimentCheck.hasActiveExperiment("NATIVE", key.value())) {
            throw new ActiveExperimentConflictException("NATIVE", key.value());
        }
        Integer latest = engine.latestPublishedVersion();
        if (latest == null) {
            throw new PublishedSnapshotNotFoundException(key.value(), null);
        }
        if (expectedLatestVersion != null && !Objects.equals(latest, expectedLatestVersion)) {
            throw new EngineConcurrencyException(key.value());
        }
        if (Objects.equals(latest, targetVersion)) {
            throw new RollbackSameVersionException(key.value(), targetVersion);
        }

        RuleSnapshot targetSnapshot = snapshotRepository.findByEngineKeyAndVersion(key, targetVersion)
            .orElseThrow(() -> new PublishedSnapshotNotFoundException(key.value(), targetVersion));

        Instant now = Instant.now(clock);
        int nextVersion = versionSequencePort.allocateNextVersionAndMarkPublished(key, now);
        String releaseNotes = "Rollback para v%d: %s".formatted(targetVersion, cleanReason);
        if (releaseNotes.length() > RuleSnapshot.MAX_RELEASE_NOTES_LENGTH) {
            releaseNotes = releaseNotes.substring(0, RuleSnapshot.MAX_RELEASE_NOTES_LENGTH);
        }

        RuleSnapshot newSnapshot = new RuleSnapshot(
            idGenerator.get(),
            key,
            nextVersion,
            targetSnapshot.contractSnapshot(),
            targetSnapshot.ruleDefinition(),
            targetSnapshot.checksumSha256(),
            releaseNotes,
            PublicationDispatch.pending(idGenerator.get()),
            actorId,
            now,
            targetVersion,
            cleanReason,
            targetSnapshot.staticAnalysisSummary(),
            approvedBy,
            targetSnapshot.auditPolicy(),
            null
        );

        RuleSnapshot saved = snapshotRepository.save(newSnapshot);
        if (idempotencyId != null) {
            idempotencyStore.saveIfAbsent(new IdempotencyRecord(
                idempotencyId, requestHash, saved.id(), saved.versionNumber(), now
            ));
        }

        RuleSnapshot dispatched = outboxRelay.dispatchImmediate(saved, correlationId);
        return new PublishRuleResult(dispatched, false);
    }

    static String validateReason(String reason) {
        if (reason == null || reason.trim().length() < 5 || reason.trim().length() > 500) {
            throw new InvalidEngineMetadataException("reason", "Justificativa do rollback deve ter entre 5 e 500 caracteres.");
        }
        return reason.trim();
    }

    private static String hash(String payload) {
        try {
            return HEX.formatHex(MessageDigest.getInstance("SHA-256").digest(payload.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }
}
