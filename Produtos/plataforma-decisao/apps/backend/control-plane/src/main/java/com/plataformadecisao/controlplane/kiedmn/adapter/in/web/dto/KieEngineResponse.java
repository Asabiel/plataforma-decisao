package com.plataformadecisao.controlplane.kiedmn.adapter.in.web.dto;

import java.time.Instant;

/**
 * Representação completa de um motor Apache KIE DMN retornada pela API REST.
 */
public record KieEngineResponse(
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
