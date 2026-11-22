package com.plataformadecisao.controlplane.kiedmn.adapter.in.web.dto;

import java.time.Instant;

/**
 * Resumo paginado de motor Apache KIE DMN retornado na listagem {@code GET /api/v1/kie-engines}.
 */
public record KieEngineSummaryResponse(
    String id,
    String engineKey,
    String engineType,
    String name,
    String description,
    String modelNamespace,
    String modelName,
    Integer latestPublishedVersion,
    Long version,
    Instant createdAt,
    Instant updatedAt
) {
}
