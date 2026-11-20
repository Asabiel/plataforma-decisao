package com.plataformadecisao.controlplane.engine.adapter.in.web.dto;

import java.time.Instant;
import java.util.List;

/**
 * Representação completa de um motor de decisão retornada pela API REST.
 */
public record EngineResponse(
    String id,
    String engineKey,
    String name,
    String description,
    List<InputFieldResponse> inputFields,
    List<OutputFieldResponse> outputFields,
    Integer latestPublishedVersion,
    Long version,
    Instant createdAt,
    Instant updatedAt
) {
}
