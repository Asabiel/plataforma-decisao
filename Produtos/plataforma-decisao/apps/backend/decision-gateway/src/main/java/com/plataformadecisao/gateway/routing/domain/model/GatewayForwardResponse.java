package com.plataformadecisao.gateway.routing.domain.model;

public record GatewayForwardResponse(
        int statusCode,
        byte[] body,
        String contentType,
        String targetEngine,
        String correlationId
) {
    public GatewayForwardResponse {
        body = body == null ? new byte[0] : body.clone();
        contentType = (contentType == null || contentType.isBlank()) ? "application/json" : contentType;
        targetEngine = targetEngine == null ? "" : targetEngine;
        correlationId = correlationId == null ? "" : correlationId;
    }

    @Override
    public byte[] body() {
        return body.clone();
    }
}
