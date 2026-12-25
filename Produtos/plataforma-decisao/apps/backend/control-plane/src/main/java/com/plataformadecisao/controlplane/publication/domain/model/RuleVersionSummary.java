package com.plataformadecisao.controlplane.publication.domain.model;

import com.plataformadecisao.core.analysis.StaticAnalysisSummary;
import java.time.Instant;

/**
 * Resumo paginado de uma versão publicada para histórico no Portal (US-018..US-021).
 */
public record RuleVersionSummary(
    String id,
    String engineKey,
    int versionNumber,
    String checksumSha256,
    String releaseNotes,
    PublicationDispatchStatus publicationStatus,
    String publishedBy,
    Instant publishedAt,
    int ruleCount,
    int activeRuleCount,
    Integer rollbackOfVersion,
    String rollbackReason,
    StaticAnalysisSummary staticAnalysisSummary,
    String approvedBy
) {
    public RuleVersionSummary(
        String id,
        String engineKey,
        int versionNumber,
        String checksumSha256,
        String releaseNotes,
        PublicationDispatchStatus publicationStatus,
        String publishedBy,
        Instant publishedAt,
        int ruleCount,
        int activeRuleCount
    ) {
        this(id, engineKey, versionNumber, checksumSha256, releaseNotes, publicationStatus,
            publishedBy, publishedAt, ruleCount, activeRuleCount, null, null, null, null);
    }
}
