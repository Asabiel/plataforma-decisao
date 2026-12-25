package com.plataformadecisao.controlplane.connector.domain.model;

import java.util.Map;

public record ConnectorTestResult(
        String status,
        long latencyMs,
        int httpStatus,
        Map<String, Object> mappedOutput,
        String warning
) {
    public ConnectorTestResult {
        mappedOutput = mappedOutput == null ? Map.of() : Map.copyOf(mappedOutput);
    }
}
