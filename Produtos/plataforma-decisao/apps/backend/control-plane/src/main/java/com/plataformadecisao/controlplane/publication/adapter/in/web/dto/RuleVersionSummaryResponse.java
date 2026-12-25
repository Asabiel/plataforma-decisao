package com.plataformadecisao.controlplane.publication.adapter.in.web.dto;

import com.plataformadecisao.controlplane.publication.domain.model.PublicationDispatchStatus;
import com.plataformadecisao.core.analysis.StaticAnalysisSummary;
import java.time.Instant;

/**
 * DTO resumido para listagem paginada do histórico de versões publicadas.
 */
public record RuleVersionSummaryResponse(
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
    public RuleVersionSummaryResponse(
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
