package com.plataformadecisao.gateway.routing.domain.model;

import java.util.Objects;

public record GatewayForwardRequest(
        GatewayEngineType engineType,
        String engineKey,
        byte[] body,
        String contentType,
        String correlationId,
        int timeoutMs
) {
    public GatewayForwardRequest {
        Objects.requireNonNull(engineType, "engineType é obrigatório");
        if (engineKey == null || engineKey.isBlank()) {
            throw new IllegalArgumentException("engineKey é obrigatório");
        }
        body = body == null ? new byte[0] : body.clone();
        contentType = (contentType == null || contentType.isBlank()) ? "application/json" : contentType;
        correlationId = (correlationId == null || correlationId.isBlank()) ? "unknown" : correlationId;
        if (timeoutMs < 50 || timeoutMs > 30000) {
            throw new IllegalArgumentException("timeoutMs deve estar entre 50 e 30000");
        }
    }

    @Override
    public byte[] body() {
        return body.clone();
    }
}
