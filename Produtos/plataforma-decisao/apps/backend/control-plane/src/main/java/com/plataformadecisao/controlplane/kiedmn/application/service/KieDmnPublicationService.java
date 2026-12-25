package com.plataformadecisao.controlplane.kiedmn.application.service;

import com.plataformadecisao.controlplane.experiment.domain.exception.ExperimentExceptions.ActiveExperimentConflictException;
import com.plataformadecisao.controlplane.experiment.domain.port.out.ActiveExperimentCheckPort;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.InvalidKieEngineMetadataException;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieDmnDraftConcurrencyException;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieDmnDraftNotFoundException;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieDmnPublishedSnapshotNotFoundException;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieEngineNotFoundException;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieIdempotencyConflictException;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnDraft;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnModelSummary;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnSnapshot;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieEngine;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieIdempotencyRecord;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KiePublicationDispatch;
import com.plataformadecisao.controlplane.kiedmn.domain.model.PublishKieDmnCommand;
import com.plataformadecisao.controlplane.kiedmn.domain.model.PublishKieDmnResult;
import com.plataformadecisao.controlplane.kiedmn.domain.model.PublishedKieVersionsPage;
import com.plataformadecisao.controlplane.kiedmn.domain.port.in.GetLatestPublishedKieVersionUseCase;
import com.plataformadecisao.controlplane.kiedmn.domain.port.in.GetPublishedKieVersionUseCase;
import com.plataformadecisao.controlplane.kiedmn.domain.port.in.ListPublishedKieVersionsUseCase;
import com.plataformadecisao.controlplane.kiedmn.domain.port.in.PublishKieDmnVersionUseCase;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.DmnModelValidatorPort;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieDmnDraftRepositoryPort;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieDmnSnapshotRepositoryPort;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieEngineRepositoryPort;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieEngineVersionSequencePort;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieIdempotencyStorePort;
import com.plataformadecisao.core.audit.AuditPolicy;
import com.plataformadecisao.core.engine.EngineKey;
import com.plataformadecisao.core.publication.DmnSnapshotChecksum;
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
 * Orquestra publicação imutável de snapshots DMN (.dmn) com revalidação anti-XXE/512 KB,
 * checksum SHA-256, idempotência via {@code Idempotency-Key} e Embedded Outbox (US-012).
 */
public class KieDmnPublicationService implements
    PublishKieDmnVersionUseCase,
    ListPublishedKieVersionsUseCase,
    GetPublishedKieVersionUseCase,
    GetLatestPublishedKieVersionUseCase {

    private static final HexFormat HEX = HexFormat.of();

    private final KieEngineRepositoryPort engineRepository;
    private final KieDmnDraftRepositoryPort draftRepository;
    private final DmnModelValidatorPort modelValidator;
    private final KieDmnSnapshotRepositoryPort snapshotRepository;
    private final KieEngineVersionSequencePort versionSequencePort;
    private final KieIdempotencyStorePort idempotencyStore;
    private final KieDmnPublicationOutboxRelay outboxRelay;
    private final Clock clock;
    private final Supplier<String> idGenerator;
    private ActiveExperimentCheckPort activeExperimentCheck = ActiveExperimentCheckPort.NOOP;

    public KieDmnPublicationService(
        KieEngineRepositoryPort engineRepository,
        KieDmnDraftRepositoryPort draftRepository,
        DmnModelValidatorPort modelValidator,
        KieDmnSnapshotRepositoryPort snapshotRepository,
        KieEngineVersionSequencePort versionSequencePort,
        KieIdempotencyStorePort idempotencyStore,
        KieDmnPublicationOutboxRelay outboxRelay,
        Clock clock,
        Supplier<String> idGenerator
    ) {
        this.engineRepository = Objects.requireNonNull(engineRepository);
        this.draftRepository = Objects.requireNonNull(draftRepository);
        this.modelValidator = Objects.requireNonNull(modelValidator);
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

    @Override
    public PublishKieDmnResult publish(PublishKieDmnCommand command) {
        Objects.requireNonNull(command, "PublishKieDmnCommand não pode ser nulo.");
        EngineKey key = new EngineKey(command.engineKey());

        String idempotencyId = command.idempotencyKey() != null
            ? key.value() + ":" + command.idempotencyKey()
            : null;
        String requestHash = computeRequestHash(key.value(), command.expectedDraftVersion(), command.releaseNotes());

        if (idempotencyId != null) {
            Optional<PublishKieDmnResult> replayed = resolveIdempotentReplay(
                key,
                idempotencyId,
                command.idempotencyKey(),
                requestHash
            );
            if (replayed.isPresent()) {
                return replayed.get();
            }
        }

        ensureEngineExists(key);

        if (activeExperimentCheck.hasActiveExperiment("APACHE_KIE_DMN", key.value())) {
            throw new ActiveExperimentConflictException("APACHE_KIE_DMN", key.value());
        }

        KieDmnDraft draft = draftRepository.findByEngineKey(key)
            .orElseThrow(() -> new KieDmnDraftNotFoundException(key.value()));

        if (!Objects.equals(draft.version(), command.expectedDraftVersion())) {
            throw new KieDmnDraftConcurrencyException(key.value());
        }

        // Revalida tamanho UTF-8 <= 512 KB, política anti-XXE e compilação KIE DMN antes de alocar sequência (RN-014)
        KieDmnModelSummary validatedSummary = modelValidator.validateAndExtractSummary(draft.dmnXml());
        int verifiedSizeBytes = KieDmnDraft.calculateUtf8SizeBytes(draft.dmnXml());
        String checksumSha256 = DmnSnapshotChecksum.computeSha256(draft.dmnXml());

        Instant publishedAt = Instant.now(clock);
        int versionNumber = versionSequencePort.allocateNextVersionAndMarkPublished(key, publishedAt);
        String snapshotId = idGenerator.get();
        String eventId = idGenerator.get();

        AuditPolicy auditPolicy = engineRepository.findByEngineKey(key)
            .map(e -> e.policies().auditPolicy())
            .orElse(AuditPolicy.DEFAULT);
        KieDmnSnapshot toPersist = new KieDmnSnapshot(
            snapshotId,
            key,
            versionNumber,
            draft.dmnXml(),
            validatedSummary,
            verifiedSizeBytes,
            checksumSha256,
            command.releaseNotes(),
            KiePublicationDispatch.pending(eventId),
            command.actorId(),
            publishedAt,
            null,
            null,
            null,
            command.approvedBy(),
            auditPolicy,
            null
        );

        KieDmnSnapshot savedSnapshot = snapshotRepository.save(toPersist);
        versionSequencePort.updateDraftBasedOnVersion(key, savedSnapshot.versionNumber());

        if (idempotencyId != null) {
            idempotencyStore.saveIfAbsent(new KieIdempotencyRecord(
                idempotencyId,
                requestHash,
                savedSnapshot.id(),
                savedSnapshot.versionNumber(),
                publishedAt
            ));
        }

        KieDmnSnapshot dispatched = outboxRelay.dispatchImmediate(savedSnapshot, command.correlationId());
        return new PublishKieDmnResult(dispatched, false);
    }

    @Override
    public PublishedKieVersionsPage list(ListPublishedKieVersionsQuery query) {
        Objects.requireNonNull(query, "ListPublishedKieVersionsQuery não pode ser nula.");
        EngineKey key = new EngineKey(query.engineKey());
        ensureEngineExists(key);
        return snapshotRepository.findPageByEngineKeyOrderByVersionDesc(key, query.page(), query.size());
    }

    @Override
    public KieDmnSnapshot getByEngineKeyAndVersion(String rawEngineKey, int versionNumber) {
        EngineKey key = new EngineKey(rawEngineKey);
        if (versionNumber < 1) {
            throw new InvalidKieEngineMetadataException(
                "versionNumber",
                "O número da versão publicada DMN deve ser >= 1."
            );
        }
        ensureEngineExists(key);
        return snapshotRepository.findByEngineKeyAndVersion(key, versionNumber)
            .orElseThrow(() -> new KieDmnPublishedSnapshotNotFoundException(key.value(), versionNumber));
    }

    @Override
    public KieDmnSnapshot getLatestByEngineKey(String rawEngineKey) {
        EngineKey key = new EngineKey(rawEngineKey);
        ensureEngineExists(key);
        return snapshotRepository.findLatestByEngineKey(key)
            .orElseThrow(() -> new KieDmnPublishedSnapshotNotFoundException(key.value(), null));
    }

    private Optional<PublishKieDmnResult> resolveIdempotentReplay(
        EngineKey key,
        String idempotencyId,
        String rawIdempotencyKey,
        String requestHash
    ) {
        Optional<KieIdempotencyRecord> existingOpt = idempotencyStore.findById(idempotencyId);
        if (existingOpt.isEmpty()) {
            return Optional.empty();
        }
        KieIdempotencyRecord existing = existingOpt.get();
        if (!existing.requestHash().equals(requestHash)) {
            throw new KieIdempotencyConflictException(key.value(), rawIdempotencyKey);
        }
        KieDmnSnapshot existingSnapshot = snapshotRepository.findById(existing.snapshotId())
            .or(() -> snapshotRepository.findByEngineKeyAndVersion(key, existing.versionNumber()))
            .orElseThrow(() -> new KieDmnPublishedSnapshotNotFoundException(key.value(), existing.versionNumber()));
        return Optional.of(new PublishKieDmnResult(existingSnapshot, true));
    }

    private void ensureEngineExists(EngineKey key) {
        if (!engineRepository.existsByEngineKey(key)) {
            throw new KieEngineNotFoundException(key.value());
        }
    }

    static String computeRequestHash(String engineKey, Long expectedDraftVersion, String releaseNotes) {
        StringBuilder canonical = new StringBuilder();
        canonical.append(engineKey.length()).append(':').append(engineKey).append('|');
        canonical.append(expectedDraftVersion).append('|');
        if (releaseNotes == null) {
            canonical.append("NULL");
        } else {
            canonical.append(releaseNotes.length()).append(':').append(releaseNotes);
        }
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HEX.formatHex(digest.digest(canonical.toString().getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("Algoritmo SHA-256 indisponível na JVM.", ex);
        }
    }
}
