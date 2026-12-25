package com.plataformadecisao.controlplane.kiedmn.application.service;

import com.plataformadecisao.controlplane.experiment.domain.exception.ExperimentExceptions.ActiveExperimentConflictException;
import com.plataformadecisao.controlplane.experiment.domain.port.out.ActiveExperimentCheckPort;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.InvalidKieEngineMetadataException;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieDmnPublishedSnapshotNotFoundException;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieEngineConcurrencyException;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieEngineNotFoundException;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieIdempotencyConflictException;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnSnapshot;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieEngine;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieIdempotencyRecord;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KiePublicationDispatch;
import com.plataformadecisao.controlplane.kiedmn.domain.model.PublishKieDmnResult;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieDmnSnapshotRepositoryPort;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieEngineRepositoryPort;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieEngineVersionSequencePort;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieIdempotencyStorePort;
import com.plataformadecisao.controlplane.publication.domain.exception.RollbackSameVersionException;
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
 * Executa rollback imutável (vN+1) para motores Apache KIE DMN preservando RN-006 e RN-019 (US-018).
 */
public class RollbackKieDmnVersionService {

    private static final HexFormat HEX = HexFormat.of();

    private final KieEngineRepositoryPort engineRepository;
    private final KieDmnSnapshotRepositoryPort snapshotRepository;
    private final KieEngineVersionSequencePort versionSequencePort;
    private final KieIdempotencyStorePort idempotencyStore;
    private final KieDmnPublicationOutboxRelay outboxRelay;
    private final Clock clock;
    private final Supplier<String> idGenerator;
    private ActiveExperimentCheckPort activeExperimentCheck = ActiveExperimentCheckPort.NOOP;

    public RollbackKieDmnVersionService(
        KieEngineRepositoryPort engineRepository,
        KieDmnSnapshotRepositoryPort snapshotRepository,
        KieEngineVersionSequencePort versionSequencePort,
        KieIdempotencyStorePort idempotencyStore,
        KieDmnPublicationOutboxRelay outboxRelay,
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

    public PublishKieDmnResult rollback(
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
        if (reason == null || reason.trim().length() < 5 || reason.trim().length() > 500) {
            throw new InvalidKieEngineMetadataException("reason", "Justificativa do rollback deve ter entre 5 e 500 caracteres.");
        }
        String cleanReason = reason.trim();
        if (targetVersion < 1) {
            throw new InvalidKieEngineMetadataException("versionNumber", "Versão alvo do rollback deve ser >= 1.");
        }

        String idempotencyId = (idempotencyKey != null && !idempotencyKey.isBlank())
            ? key.value() + ":ROLLBACK:" + idempotencyKey.trim()
            : null;
        String requestHash = hash("ROLLBACK|" + key.value() + "|" + targetVersion + "|" + cleanReason);

        if (idempotencyId != null) {
            Optional<KieIdempotencyRecord> existing = idempotencyStore.findById(idempotencyId);
            if (existing.isPresent()) {
                KieIdempotencyRecord rec = existing.get();
                if (!Objects.equals(rec.requestHash(), requestHash)) {
                    throw new KieIdempotencyConflictException(key.value(), idempotencyKey);
                }
                KieDmnSnapshot replayed = snapshotRepository.findById(rec.snapshotId())
                    .orElseThrow(() -> new KieDmnPublishedSnapshotNotFoundException(key.value(), rec.versionNumber()));
                return new PublishKieDmnResult(replayed, true);
            }
        }

        KieEngine engine = engineRepository.findByEngineKey(key)
            .orElseThrow(() -> new KieEngineNotFoundException(key.value()));
        if (activeExperimentCheck.hasActiveExperiment("APACHE_KIE_DMN", key.value())) {
            throw new ActiveExperimentConflictException("APACHE_KIE_DMN", key.value());
        }
        Integer latest = engine.latestPublishedVersion();
        if (latest == null) {
            throw new KieDmnPublishedSnapshotNotFoundException(key.value(), null);
        }
        if (expectedLatestVersion != null && !Objects.equals(latest, expectedLatestVersion)) {
            throw new KieEngineConcurrencyException(key.value());
        }
        if (Objects.equals(latest, targetVersion)) {
            throw new RollbackSameVersionException(key.value(), targetVersion);
        }

        KieDmnSnapshot targetSnapshot = snapshotRepository.findByEngineKeyAndVersion(key, targetVersion)
            .orElseThrow(() -> new KieDmnPublishedSnapshotNotFoundException(key.value(), targetVersion));

        Instant now = Instant.now(clock);
        int nextVersion = versionSequencePort.allocateNextVersionAndMarkPublished(key, now);
        String releaseNotes = "Rollback para v%d: %s".formatted(targetVersion, cleanReason);
        if (releaseNotes.length() > KieDmnSnapshot.MAX_RELEASE_NOTES_LENGTH) {
            releaseNotes = releaseNotes.substring(0, KieDmnSnapshot.MAX_RELEASE_NOTES_LENGTH);
        }

        KieDmnSnapshot newSnapshot = new KieDmnSnapshot(
            idGenerator.get(),
            key,
            nextVersion,
            targetSnapshot.dmnXml(),
            targetSnapshot.modelSummary(),
            targetSnapshot.xmlSizeBytes(),
            targetSnapshot.checksumSha256(),
            releaseNotes,
            KiePublicationDispatch.pending(idGenerator.get()),
            actorId,
            now,
            targetVersion,
            cleanReason,
            targetSnapshot.staticAnalysisSummary(),
            approvedBy,
            targetSnapshot.auditPolicy(),
            null
        );

        KieDmnSnapshot saved = snapshotRepository.save(newSnapshot);
        if (idempotencyId != null) {
            idempotencyStore.saveIfAbsent(new KieIdempotencyRecord(
                idempotencyId, requestHash, saved.id(), saved.versionNumber(), now
            ));
        }

        KieDmnSnapshot dispatched = outboxRelay.dispatchImmediate(saved, correlationId);
        return new PublishKieDmnResult(dispatched, false);
    }

    private static String hash(String payload) {
        try {
            return HEX.formatHex(MessageDigest.getInstance("SHA-256").digest(payload.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }
}
