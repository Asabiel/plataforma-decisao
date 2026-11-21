package com.plataformadecisao.controlplane.publication.adapter.in.web.dto;

import com.plataformadecisao.controlplane.publication.domain.model.PublicationDispatchStatus;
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
    int activeRuleCount
) {
}
