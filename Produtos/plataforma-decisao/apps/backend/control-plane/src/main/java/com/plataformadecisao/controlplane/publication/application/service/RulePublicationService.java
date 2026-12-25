package com.plataformadecisao.controlplane.publication.application.service;

import com.plataformadecisao.controlplane.engine.domain.exception.EngineNotFoundException;
import com.plataformadecisao.controlplane.engine.domain.exception.InvalidEngineMetadataException;
import com.plataformadecisao.controlplane.engine.domain.model.DecisionEngine;
import com.plataformadecisao.controlplane.engine.domain.port.out.EngineRepositoryPort;
import com.plataformadecisao.controlplane.experiment.domain.exception.ExperimentExceptions.ActiveExperimentConflictException;
import com.plataformadecisao.controlplane.experiment.domain.port.out.ActiveExperimentCheckPort;
import com.plataformadecisao.controlplane.publication.domain.exception.EmptyRuleSetPublicationException;
import com.plataformadecisao.controlplane.publication.domain.exception.IdempotencyConflictException;
import com.plataformadecisao.controlplane.publication.domain.model.IdempotencyRecord;
import com.plataformadecisao.controlplane.publication.domain.model.PublicationDispatch;
import com.plataformadecisao.controlplane.publication.domain.model.PublishRuleCommand;
import com.plataformadecisao.controlplane.publication.domain.model.PublishRuleResult;
import com.plataformadecisao.controlplane.publication.domain.model.PublishedVersionsPage;
import com.plataformadecisao.controlplane.publication.domain.model.RuleSnapshot;
import com.plataformadecisao.controlplane.publication.domain.port.in.GetLatestPublishedVersionUseCase;
import com.plataformadecisao.controlplane.publication.domain.port.in.GetPublishedVersionUseCase;
import com.plataformadecisao.controlplane.publication.domain.port.in.ListPublishedVersionsUseCase;
import com.plataformadecisao.controlplane.publication.domain.port.in.PublishRuleVersionUseCase;
import com.plataformadecisao.controlplane.publication.domain.port.out.EngineVersionSequencePort;
import com.plataformadecisao.controlplane.publication.domain.port.out.IdempotencyStorePort;
import com.plataformadecisao.controlplane.publication.domain.port.out.RuleSnapshotRepositoryPort;
import com.plataformadecisao.controlplane.ruleset.domain.exception.RuleDraftConcurrencyException;
import com.plataformadecisao.controlplane.ruleset.domain.exception.RuleDraftNotFoundException;
import com.plataformadecisao.controlplane.ruleset.domain.model.RuleDraft;
import com.plataformadecisao.controlplane.ruleset.domain.port.out.RuleDraftRepositoryPort;
import com.plataformadecisao.controlplane.sandbox.domain.exception.PublishedSnapshotNotFoundException;
import com.plataformadecisao.core.audit.AuditPolicy;
import com.plataformadecisao.core.engine.EngineKey;
import com.plataformadecisao.core.engine.InputFieldDefinition;
import com.plataformadecisao.core.engine.InvalidEngineContractException;
import com.plataformadecisao.core.engine.OutputFieldDefinition;
import com.plataformadecisao.core.publication.RuleSnapshotChecksum;
import com.plataformadecisao.core.rule.DecisionRule;
import com.plataformadecisao.core.rule.DecisionTableDefinition;
import com.plataformadecisao.core.rule.RuleContractValidator;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * Orquestra validação de regras de negócio (RN-002, RN-003, RN-006), idempotência de requisição,
 * alocação atômica de versão e gravação imutável do snapshot de publicação com Embedded Outbox.
 */
public class RulePublicationService implements
    PublishRuleVersionUseCase,
    ListPublishedVersionsUseCase,
    GetPublishedVersionUseCase,
    GetLatestPublishedVersionUseCase {

    private static final HexFormat HEX = HexFormat.of();

    private final EngineRepositoryPort engineRepository;
    private final RuleDraftRepositoryPort draftRepository;
    private final RuleSnapshotRepositoryPort snapshotRepository;
    private final EngineVersionSequencePort versionSequencePort;
    private final IdempotencyStorePort idempotencyStore;
    private final RulePublicationOutboxRelay outboxRelay;
    private final Clock clock;
    private final Supplier<String> idGenerator;
    private ActiveExperimentCheckPort activeExperimentCheck = ActiveExperimentCheckPort.NOOP;

    public RulePublicationService(
        EngineRepositoryPort engineRepository,
        RuleDraftRepositoryPort draftRepository,
        RuleSnapshotRepositoryPort snapshotRepository,
        EngineVersionSequencePort versionSequencePort,
        IdempotencyStorePort idempotencyStore,
        RulePublicationOutboxRelay outboxRelay,
        Clock clock,
        Supplier<String> idGenerator
    ) {
        this.engineRepository = Objects.requireNonNull(engineRepository);
        this.draftRepository = Objects.requireNonNull(draftRepository);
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
    public PublishRuleResult publish(PublishRuleCommand command) {
        Objects.requireNonNull(command, "PublishRuleCommand não pode ser nulo.");
        EngineKey key = new EngineKey(command.engineKey());

        String idempotencyId = command.idempotencyKey() != null
            ? key.value() + ":" + command.idempotencyKey()
            : null;
        String requestHash = computeRequestHash(key.value(), command.expectedDraftVersion(), command.releaseNotes());

        if (idempotencyId != null) {
            Optional<PublishRuleResult> replayed = resolveIdempotentReplay(
                key,
                idempotencyId,
                command.idempotencyKey(),
                requestHash
            );
            if (replayed.isPresent()) {
                return replayed.get();
            }
        }

        DecisionEngine engine = engineRepository.findByEngineKey(key)
            .orElseThrow(() -> new EngineNotFoundException(key.value()));

        if (activeExperimentCheck.hasActiveExperiment("NATIVE", key.value())) {
            throw new ActiveExperimentConflictException("NATIVE", key.value());
        }

        if (!engine.hasValidContractForPublication()) {
            throw InvalidEngineContractException.contractSizeViolation(
                "contract",
                "Motor '%s' não possui contrato mínimo válido para publicação (RN-002).".formatted(key.value())
            );
        }

        RuleDraft draft = draftRepository.findByEngineKey(key)
            .orElseThrow(() -> new RuleDraftNotFoundException(key.value()));

        if (!Objects.equals(draft.version(), command.expectedDraftVersion())) {
            throw new RuleDraftConcurrencyException(key.value());
        }

        DecisionTableDefinition validatedTable = RuleContractValidator.validateAndNormalize(
            draft.ruleDefinition(),
            engine.contract()
        );

        long activeRuleCount = validatedTable.rules().stream()
            .filter(DecisionRule::enabled)
            .count();
        if (activeRuleCount < 1) {
            throw new EmptyRuleSetPublicationException(key.value());
        }

        Instant publishedAt = Instant.now(clock);
        int versionNumber = versionSequencePort.allocateNextVersionAndMarkPublished(key, publishedAt);
        String snapshotId = idGenerator.get();
        String eventId = idGenerator.get();
        String checksumSha256 = RuleSnapshotChecksum.computeSha256(engine.contract(), validatedTable);

        List<String> piiFields = new ArrayList<>();
        for (InputFieldDefinition field : engine.contract().inputFields()) {
            if (field.pii()) {
                piiFields.add(field.name());
            }
        }
        for (OutputFieldDefinition field : engine.contract().outputFields()) {
            if (field.pii()) {
                piiFields.add(field.name());
            }
        }
        AuditPolicy effectiveAuditPolicy = engine.policies().auditPolicy().mergeMaskedFields(piiFields);

        RuleSnapshot snapshotToPersist = new RuleSnapshot(
            snapshotId,
            key,
            versionNumber,
            engine.contract(),
            validatedTable,
            checksumSha256,
            command.releaseNotes(),
            PublicationDispatch.pending(eventId),
            command.actorId(),
            publishedAt,
            null,
            null,
            null,
            command.approvedBy(),
            effectiveAuditPolicy,
            null
        );

        RuleSnapshot savedSnapshot = snapshotRepository.save(snapshotToPersist);
        versionSequencePort.updateDraftBasedOnVersion(key, savedSnapshot.versionNumber());

        if (idempotencyId != null) {
            idempotencyStore.saveIfAbsent(new IdempotencyRecord(
                idempotencyId,
                requestHash,
                savedSnapshot.id(),
                savedSnapshot.versionNumber(),
                publishedAt
            ));
        }

        RuleSnapshot dispatchedSnapshot = outboxRelay.dispatchImmediate(savedSnapshot, command.correlationId());
        return new PublishRuleResult(dispatchedSnapshot, false);
    }

    @Override
    public PublishedVersionsPage list(ListPublishedVersionsQuery query) {
        Objects.requireNonNull(query, "ListPublishedVersionsQuery não pode ser nula.");
        EngineKey key = new EngineKey(query.engineKey());
        ensureEngineExists(key);
        return snapshotRepository.findPageByEngineKeyOrderByVersionDesc(key, query.page(), query.size());
    }

    @Override
    public RuleSnapshot getByEngineKeyAndVersion(String rawEngineKey, int versionNumber) {
        EngineKey key = new EngineKey(rawEngineKey);
        if (versionNumber < 1) {
            throw new InvalidEngineMetadataException(
                "versionNumber",
                "O número da versão publicada deve ser >= 1."
            );
        }
        ensureEngineExists(key);
        return snapshotRepository.findByEngineKeyAndVersion(key, versionNumber)
            .orElseThrow(() -> new PublishedSnapshotNotFoundException(key.value(), versionNumber));
    }

    @Override
    public RuleSnapshot getLatestByEngineKey(String rawEngineKey) {
        EngineKey key = new EngineKey(rawEngineKey);
        ensureEngineExists(key);
        return snapshotRepository.findLatestByEngineKey(key)
            .orElseThrow(() -> new PublishedSnapshotNotFoundException(key.value(), null));
    }

    private Optional<PublishRuleResult> resolveIdempotentReplay(
        EngineKey key,
        String idempotencyId,
        String rawIdempotencyKey,
        String requestHash
    ) {
        Optional<IdempotencyRecord> existingOpt = idempotencyStore.findById(idempotencyId);
        if (existingOpt.isEmpty()) {
            return Optional.empty();
        }
        IdempotencyRecord existing = existingOpt.get();
        if (!existing.requestHash().equals(requestHash)) {
            throw new IdempotencyConflictException(key.value(), rawIdempotencyKey);
        }
        RuleSnapshot existingSnapshot = snapshotRepository.findById(existing.snapshotId())
            .or(() -> snapshotRepository.findByEngineKeyAndVersion(key, existing.versionNumber()))
            .orElseThrow(() -> new PublishedSnapshotNotFoundException(key.value(), existing.versionNumber()));
        return Optional.of(new PublishRuleResult(existingSnapshot, true));
    }

    private void ensureEngineExists(EngineKey key) {
        if (!engineRepository.existsByEngineKey(key)) {
            throw new EngineNotFoundException(key.value());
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
