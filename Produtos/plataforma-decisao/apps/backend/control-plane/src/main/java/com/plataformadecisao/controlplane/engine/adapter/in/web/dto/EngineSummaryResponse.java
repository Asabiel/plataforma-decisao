package com.plataformadecisao.controlplane.engine.adapter.in.web.dto;

import java.time.Instant;

/**
 * Representação resumida de um motor de decisão na listagem paginada.
 */
public record EngineSummaryResponse(
    String id,
    String engineKey,
    String name,
    String description,
    int inputFieldCount,
    int outputFieldCount,
    Integer latestPublishedVersion,
    Long version,
    Instant createdAt,
    Instant updatedAt
) {
}
