package com.plataformadecisao.gateway.routing.domain.model;

import java.util.Locale;

public enum GatewayEngineType {
    NATIVE,
    APACHE_KIE_DMN;

    public static GatewayEngineType parse(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("engineType é obrigatório");
        }
        return GatewayEngineType.valueOf(raw.trim().toUpperCase(Locale.ROOT));
    }
}
