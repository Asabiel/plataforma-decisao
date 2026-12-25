package com.plataformadecisao.gateway.routing.domain.model;

import java.net.URI;
import java.util.Objects;

public record GatewayRouteTarget(
        GatewayEngineType engineType,
        String engineKey,
        URI baseUri,
        String source
) {
    public GatewayRouteTarget {
        Objects.requireNonNull(engineType, "engineType é obrigatório");
        if (engineKey == null || engineKey.isBlank()) {
            throw new IllegalArgumentException("engineKey é obrigatório");
        }
        Objects.requireNonNull(baseUri, "baseUri é obrigatória");
        source = (source == null || source.isBlank()) ? "static" : source;
    }

    public String routeKey() {
        return engineType.name() + ":" + engineKey;
    }
}
