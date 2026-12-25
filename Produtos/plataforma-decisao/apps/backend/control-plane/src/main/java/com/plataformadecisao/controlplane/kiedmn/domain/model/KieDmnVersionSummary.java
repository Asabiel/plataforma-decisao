package com.plataformadecisao.controlplane.kiedmn.domain.model;

import com.plataformadecisao.core.analysis.StaticAnalysisSummary;
import java.time.Instant;
import java.util.Objects;

/**
 * Visão resumida paginada de uma versão DMN publicada (sem trafegar o XML completo na listagem).
 */
public record KieDmnVersionSummary(
    String snapshotId,
    String engineKey,
    int versionNumber,
    String modelNamespace,
    String modelName,
    int decisionCount,
    int xmlSizeBytes,
    String checksumSha256,
    String releaseNotes,
    String publishedBy,
    Instant publishedAt,
    KiePublicationDispatchStatus dispatchStatus,
    Instant publishedToKafkaAt,
    Integer rollbackOfVersion,
    String rollbackReason,
    StaticAnalysisSummary staticAnalysisSummary,
    String approvedBy
) {
    public KieDmnVersionSummary(
        String snapshotId,
        String engineKey,
        int versionNumber,
        String modelNamespace,
        String modelName,
        int decisionCount,
        int xmlSizeBytes,
        String checksumSha256,
        String releaseNotes,
        String publishedBy,
        Instant publishedAt,
        KiePublicationDispatchStatus dispatchStatus,
        Instant publishedToKafkaAt
    ) {
        this(snapshotId, engineKey, versionNumber, modelNamespace, modelName, decisionCount, xmlSizeBytes,
            checksumSha256, releaseNotes, publishedBy, publishedAt, dispatchStatus, publishedToKafkaAt,
            null, null, null, null);
    }

    public KieDmnVersionSummary {
        if (snapshotId == null || snapshotId.isBlank()) {
            throw new IllegalArgumentException("snapshotId é obrigatório.");
        }
        if (engineKey == null || engineKey.isBlank()) {
            throw new IllegalArgumentException("engineKey é obrigatório.");
        }
        if (versionNumber < 1) {
            throw new IllegalArgumentException("versionNumber deve ser >= 1.");
        }
        Objects.requireNonNull(modelNamespace, "modelNamespace é obrigatório.");
        Objects.requireNonNull(modelName, "modelName é obrigatório.");
        Objects.requireNonNull(checksumSha256, "checksumSha256 é obrigatório.");
        Objects.requireNonNull(publishedAt, "publishedAt é obrigatório.");
        Objects.requireNonNull(dispatchStatus, "dispatchStatus é obrigatório.");
    }
}
