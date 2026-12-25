package com.plataformadecisao.controlplane.kiedmn.domain.model;

import com.plataformadecisao.controlplane.kiedmn.domain.exception.InvalidKieEngineMetadataException;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieDmnPayloadTooLargeException;
import com.plataformadecisao.core.analysis.StaticAnalysisSummary;
import com.plataformadecisao.core.audit.AuditPolicy;
import com.plataformadecisao.core.engine.EngineKey;
import java.time.Instant;
import java.util.Objects;

/**
 * Snapshot imutável de um modelo DMN publicado em {@code kie_snapshots} (RN-006, RN-014, RN-019, RN-020, RN-022, RN-023, RN-025).
 */
public record KieDmnSnapshot(
    String id,
    EngineKey engineKey,
    int versionNumber,
    String dmnXml,
    KieDmnModelSummary modelSummary,
    int xmlSizeBytes,
    String checksumSha256,
    String releaseNotes,
    KiePublicationDispatch publicationDispatch,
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

    public KieDmnSnapshot(
        String id,
        EngineKey engineKey,
        int versionNumber,
        String dmnXml,
        KieDmnModelSummary modelSummary,
        int xmlSizeBytes,
        String checksumSha256,
        String releaseNotes,
        KiePublicationDispatch publicationDispatch,
        String publishedBy,
        Instant publishedAt
    ) {
        this(id, engineKey, versionNumber, dmnXml, modelSummary, xmlSizeBytes, checksumSha256,
            releaseNotes, publicationDispatch, publishedBy, publishedAt, null, null, null, null, null, null);
    }

    public KieDmnSnapshot(
        String id,
        EngineKey engineKey,
        int versionNumber,
        String dmnXml,
        KieDmnModelSummary modelSummary,
        int xmlSizeBytes,
        String checksumSha256,
        String releaseNotes,
        KiePublicationDispatch publicationDispatch,
        String publishedBy,
        Instant publishedAt,
        Integer rollbackOfVersion,
        String rollbackReason,
        StaticAnalysisSummary staticAnalysisSummary,
        String approvedBy
    ) {
        this(id, engineKey, versionNumber, dmnXml, modelSummary, xmlSizeBytes, checksumSha256,
            releaseNotes, publicationDispatch, publishedBy, publishedAt,
            rollbackOfVersion, rollbackReason, staticAnalysisSummary, approvedBy, null, null);
    }

    public KieDmnSnapshot {
        if (id == null || id.isBlank()) {
            throw new InvalidKieEngineMetadataException("snapshotId", "Identificador do snapshot DMN é obrigatório.");
        }
        id = id.trim();
        Objects.requireNonNull(engineKey, "engineKey é obrigatório.");
        if (versionNumber < 1) {
            throw new InvalidKieEngineMetadataException("versionNumber", "Versão publicada DMN deve ser >= 1.");
        }
        if (dmnXml == null || dmnXml.isBlank()) {
            throw new InvalidKieEngineMetadataException("dmnXml", "Conteúdo XML do snapshot DMN é obrigatório.");
        }
        Objects.requireNonNull(modelSummary, "modelSummary é obrigatório.");
        if (xmlSizeBytes <= 0) {
            throw new InvalidKieEngineMetadataException("xmlSizeBytes", "Tamanho em bytes do XML DMN deve ser positivo.");
        }
        if (xmlSizeBytes > KieDmnDraft.MAX_XML_BYTES) {
            throw new KieDmnPayloadTooLargeException(xmlSizeBytes, KieDmnDraft.MAX_XML_BYTES);
        }
        if (checksumSha256 == null || checksumSha256.isBlank()) {
            throw new InvalidKieEngineMetadataException("checksumSha256", "Checksum SHA-256 do snapshot é obrigatório.");
        }
        releaseNotes = normalizeOptional(releaseNotes, MAX_RELEASE_NOTES_LENGTH);
        Objects.requireNonNull(publicationDispatch, "publicationDispatch é obrigatório.");
        publishedBy = normalizeOptional(publishedBy, MAX_PUBLISHED_BY_LENGTH);
        Objects.requireNonNull(publishedAt, "publishedAt é obrigatório.");
        if (rollbackOfVersion != null && rollbackOfVersion < 1) {
            throw new InvalidKieEngineMetadataException("rollbackOfVersion", "rollbackOfVersion deve ser >= 1.");
        }
        rollbackReason = normalizeOptional(rollbackReason, MAX_RELEASE_NOTES_LENGTH);
        approvedBy = normalizeOptional(approvedBy, MAX_PUBLISHED_BY_LENGTH);
        auditPolicy = auditPolicy == null ? AuditPolicy.DEFAULT : auditPolicy;
        promotedFromExperimentId = normalizeOptional(promotedFromExperimentId, MAX_PUBLISHED_BY_LENGTH);
    }

    public KieDmnSnapshot withPublicationDispatch(KiePublicationDispatch updatedDispatch) {
        return new KieDmnSnapshot(
            id, engineKey, versionNumber, dmnXml, modelSummary, xmlSizeBytes, checksumSha256,
            releaseNotes, updatedDispatch, publishedBy, publishedAt,
            rollbackOfVersion, rollbackReason, staticAnalysisSummary, approvedBy,
            auditPolicy, promotedFromExperimentId
        );
    }

    public PublishedKieDmnSnapshot toPublishedView() {
        return new PublishedKieDmnSnapshot(engineKey.value(), versionNumber, dmnXml);
    }

    public KieDmnVersionSummary toSummary() {
        return new KieDmnVersionSummary(
            id, engineKey.value(), versionNumber, modelSummary.modelNamespace(), modelSummary.modelName(),
            modelSummary.decisionNames().size(), xmlSizeBytes, checksumSha256, releaseNotes,
            publishedBy, publishedAt, publicationDispatch.status(), publicationDispatch.publishedToKafkaAt(),
            rollbackOfVersion, rollbackReason, staticAnalysisSummary, approvedBy
        );
    }

    private static String normalizeOptional(String value, int maxLength) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        return trimmed.length() > maxLength ? trimmed.substring(0, maxLength) : trimmed;
    }
}
