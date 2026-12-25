package com.plataformadecisao.gateway.infrastructure;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.Map;

@ConfigurationProperties(prefix = "app.gateway")
public record GatewayProperties(
        int timeoutMs,
        int circuitBreakerFailureThreshold,
        int circuitBreakerOpenSeconds,
        int circuitBreakerHalfOpenCalls,
        int rateLimitRequestsPerSecond,
        boolean kubernetesDnsEnabled,
        String kubernetesNamespace,
        String kubernetesServiceSuffix,
        String kubernetesKieServiceSuffix,
        int kubernetesServicePort,
        Map<String, String> staticRoutes
) {
    public GatewayProperties {
        if (timeoutMs <= 0) timeoutMs = 3000;
        if (circuitBreakerFailureThreshold <= 0) circuitBreakerFailureThreshold = 5;
        if (circuitBreakerOpenSeconds <= 0) circuitBreakerOpenSeconds = 15;
        if (circuitBreakerHalfOpenCalls <= 0) circuitBreakerHalfOpenCalls = 2;
        if (rateLimitRequestsPerSecond <= 0) rateLimitRequestsPerSecond = 200;
        if (kubernetesNamespace == null || kubernetesNamespace.isBlank()) kubernetesNamespace = "default";
        if (kubernetesServiceSuffix == null || kubernetesServiceSuffix.isBlank()) kubernetesServiceSuffix = "-runtime";
        if (kubernetesKieServiceSuffix == null || kubernetesKieServiceSuffix.isBlank()) kubernetesKieServiceSuffix = "-kie-runtime";
        if (kubernetesServicePort <= 0) kubernetesServicePort = 8081;
        staticRoutes = staticRoutes == null ? Map.of() : Map.copyOf(staticRoutes);
    }
}
