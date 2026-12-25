package com.plataformadecisao.controlplane.kiedmn.adapter.in.web.dto;

import com.plataformadecisao.core.analysis.StaticAnalysisSummary;
import com.plataformadecisao.core.audit.AuditPolicy;
import java.time.Instant;

/**
 * Snapshot DMN publicado completo (somente leitura) retornado em /publish, /versions/latest e /versions/{n}.
 */
public record KieDmnSnapshotResponse(
    String snapshotId,
    String engineKey,
    int versionNumber,
    String dmnXml,
    KieDmnModelSummaryResponse modelSummary,
    int xmlSizeBytes,
    String checksumSha256,
    String releaseNotes,
    String publishedBy,
    Instant publishedAt,
    KieDmnPublicationDispatchResponse publicationDispatch,
    Integer rollbackOfVersion,
    String rollbackReason,
    StaticAnalysisSummary staticAnalysisSummary,
    String approvedBy,
    AuditPolicy auditPolicy,
    String promotedFromExperimentId
) {
    public KieDmnSnapshotResponse(
        String snapshotId,
        String engineKey,
        int versionNumber,
        String dmnXml,
        KieDmnModelSummaryResponse modelSummary,
        int xmlSizeBytes,
        String checksumSha256,
        String releaseNotes,
        String publishedBy,
        Instant publishedAt,
        KieDmnPublicationDispatchResponse publicationDispatch
    ) {
        this(snapshotId, engineKey, versionNumber, dmnXml, modelSummary, xmlSizeBytes, checksumSha256,
            releaseNotes, publishedBy, publishedAt, publicationDispatch, null, null, null, null, AuditPolicy.DEFAULT, null);
    }

    public KieDmnSnapshotResponse(
        String snapshotId,
        String engineKey,
        int versionNumber,
        String dmnXml,
        KieDmnModelSummaryResponse modelSummary,
        int xmlSizeBytes,
        String checksumSha256,
        String releaseNotes,
        String publishedBy,
        Instant publishedAt,
        KieDmnPublicationDispatchResponse publicationDispatch,
        Integer rollbackOfVersion,
        String rollbackReason,
        StaticAnalysisSummary staticAnalysisSummary,
        String approvedBy
    ) {
        this(snapshotId, engineKey, versionNumber, dmnXml, modelSummary, xmlSizeBytes, checksumSha256,
            releaseNotes, publishedBy, publishedAt, publicationDispatch,
            rollbackOfVersion, rollbackReason, staticAnalysisSummary, approvedBy, AuditPolicy.DEFAULT, null);
    }
}
