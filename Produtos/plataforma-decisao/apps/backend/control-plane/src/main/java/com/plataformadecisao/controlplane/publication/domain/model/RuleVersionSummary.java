package com.plataformadecisao.controlplane.publication.domain.model;

import java.time.Instant;

/**
 * Resumo paginado de uma versão publicada para histórico no Portal.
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
    int activeRuleCount
) {
}
