package com.plataformadecisao.controlplane.publication.domain.model;

import com.plataformadecisao.controlplane.engine.domain.exception.InvalidEngineMetadataException;
import com.plataformadecisao.core.analysis.StaticAnalysisSummary;
import com.plataformadecisao.core.audit.AuditPolicy;
import com.plataformadecisao.core.engine.EngineContract;
import com.plataformadecisao.core.engine.EngineKey;
import com.plataformadecisao.core.rule.DecisionRule;
import com.plataformadecisao.core.rule.DecisionTableDefinition;
import java.time.Instant;
import java.util.Objects;

/**
 * Snapshot estritamente imutável de uma versão publicada de regras (RN-006, RN-019, RN-020, RN-022, RN-023, RN-025, ADR-0002).
 */
public record RuleSnapshot(
    String id,
    EngineKey engineKey,
    int versionNumber,
    EngineContract contractSnapshot,
    DecisionTableDefinition ruleDefinition,
    String checksumSha256,
    String releaseNotes,
    PublicationDispatch publicationDispatch,
    String publishedBy,
    Instant publishedAt,
    Integer rollbackOfVersion,
    String rollbackReason,
    StaticAnalysisSummary staticAnalysisSummary,
    String approvedBy,
    AuditPolicy auditPolicy,
    String promotedFromExperimentId
) {

    public static final int MAX_RELEASE_NOTES_LENGTH = 500;
    public static final int MAX_PUBLISHED_BY_LENGTH = 120;

    public RuleSnapshot(
        String id,
        EngineKey engineKey,
        int versionNumber,
        EngineContract contractSnapshot,
        DecisionTableDefinition ruleDefinition,
        String checksumSha256,
        String releaseNotes,
        PublicationDispatch publicationDispatch,
        String publishedBy,
        Instant publishedAt
    ) {
        this(id, engineKey, versionNumber, contractSnapshot, ruleDefinition, checksumSha256,
            releaseNotes, publicationDispatch, publishedBy, publishedAt, null, null, null, null, null, null);
    }

    public RuleSnapshot(
        String id,
        EngineKey engineKey,
        int versionNumber,
        EngineContract contractSnapshot,
        DecisionTableDefinition ruleDefinition,
        String checksumSha256,
        String releaseNotes,
        PublicationDispatch publicationDispatch,
        String publishedBy,
        Instant publishedAt,
        Integer rollbackOfVersion,
        String rollbackReason,
        StaticAnalysisSummary staticAnalysisSummary,
        String approvedBy
    ) {
        this(id, engineKey, versionNumber, contractSnapshot, ruleDefinition, checksumSha256,
            releaseNotes, publicationDispatch, publishedBy, publishedAt,
            rollbackOfVersion, rollbackReason, staticAnalysisSummary, approvedBy, null, null);
    }

    public RuleSnapshot {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("O id do snapshot é obrigatório.");
        }
        id = id.trim();
        Objects.requireNonNull(engineKey, "O engineKey do snapshot é obrigatório.");
        if (versionNumber < 1) {
            throw new IllegalArgumentException("O número da versão publicada deve ser >= 1.");
        }
        Objects.requireNonNull(contractSnapshot, "O contractSnapshot do snapshot é obrigatório.");
        Objects.requireNonNull(ruleDefinition, "A definição de regras do snapshot é obrigatória.");
        if (checksumSha256 == null || checksumSha256.isBlank()) {
            throw new IllegalArgumentException("O checksumSha256 do snapshot é obrigatório.");
        }
        checksumSha256 = checksumSha256.trim();
        releaseNotes = normalizeReleaseNotes(releaseNotes);
        Objects.requireNonNull(publicationDispatch, "O publicationDispatch do snapshot é obrigatório.");
        publishedBy = normalizeActor(publishedBy);
        Objects.requireNonNull(publishedAt, "O instante publishedAt do snapshot é obrigatório.");
        if (rollbackOfVersion != null && rollbackOfVersion < 1) {
            throw new IllegalArgumentException("rollbackOfVersion deve ser >= 1 quando informado.");
        }
        rollbackReason = normalizeReleaseNotes(rollbackReason);
        approvedBy = normalizeActor(approvedBy);
        auditPolicy = auditPolicy == null ? AuditPolicy.DEFAULT : auditPolicy;
        promotedFromExperimentId = normalizeActor(promotedFromExperimentId);
    }

    public RuleSnapshot withPublicationDispatch(PublicationDispatch dispatch) {
        return new RuleSnapshot(
            id, engineKey, versionNumber, contractSnapshot, ruleDefinition, checksumSha256,
            releaseNotes, dispatch, publishedBy, publishedAt,
            rollbackOfVersion, rollbackReason, staticAnalysisSummary, approvedBy,
            auditPolicy, promotedFromExperimentId
        );
    }

    public RuleVersionSummary toSummary() {
        int totalRules = ruleDefinition.rules().size();
        int activeRules = (int) ruleDefinition.rules().stream()
            .filter(DecisionRule::enabled)
            .count();
        return new RuleVersionSummary(
            id, engineKey.value(), versionNumber, checksumSha256, releaseNotes,
            publicationDispatch.status(), publishedBy, publishedAt, totalRules, activeRules,
            rollbackOfVersion, rollbackReason, staticAnalysisSummary, approvedBy
        );
    }

    private static String normalizeReleaseNotes(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        if (trimmed.length() > MAX_RELEASE_NOTES_LENGTH) {
            throw new InvalidEngineMetadataException(
                "releaseNotes",
                "Notas da versão devem ter no máximo %d caracteres.".formatted(MAX_RELEASE_NOTES_LENGTH)
            );
        }
        return trimmed;
    }

    private static String normalizeActor(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        return trimmed.length() > MAX_PUBLISHED_BY_LENGTH
            ? trimmed.substring(0, MAX_PUBLISHED_BY_LENGTH)
            : trimmed;
    }
}
