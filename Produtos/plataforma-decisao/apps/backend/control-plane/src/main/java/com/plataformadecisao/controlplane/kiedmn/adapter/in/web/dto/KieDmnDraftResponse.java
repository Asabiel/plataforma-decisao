package com.plataformadecisao.controlplane.kiedmn.adapter.in.web.dto;

import java.time.Instant;

/**
 * Representação REST do rascunho (.dmn) em edição para um motor Apache KIE DMN.
 */
public record KieDmnDraftResponse(
    String id,
    String engineKey,
    String dmnXml,
    KieDmnModelSummaryResponse modelSummary,
    int xmlSizeBytes,
    Integer basedOnVersion,
    Long version,
    String updatedBy,
    Instant createdAt,
    Instant updatedAt
) {
}
