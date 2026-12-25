package com.plataformadecisao.gateway.routing.domain.port;

import com.plataformadecisao.core.resilience.SimpleCircuitBreaker;
import com.plataformadecisao.gateway.routing.domain.model.GatewayEngineType;

public interface GatewayMetricsPort {
    void recordRequest(GatewayEngineType engineType, String engineKey, int statusCode, long durationNanos);

    void recordCircuitState(GatewayEngineType engineType, String engineKey, SimpleCircuitBreaker.State state);
}
