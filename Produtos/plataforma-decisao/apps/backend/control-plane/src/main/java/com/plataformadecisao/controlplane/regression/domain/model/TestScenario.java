package com.plataformadecisao.controlplane.regression.domain.model;

import java.time.Instant;
import java.util.Map;
import java.util.Objects;

/**
 * Cenário de teste de regressão salvo e versionado por motor (US-020, RN-021).
 */
public record TestScenario(
    String id,
    String engineType,
    String engineKey,
    String name,
    String description,
    Map<String, Object> input,
    Map<String, Object> expectedOutput,
    Boolean expectedMatched,
    boolean enabled,
    String sourceFormat,
    Long version,
    String createdBy,
    Instant createdAt,
    Instant updatedAt
) {
    public TestScenario {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("id do cenário é obrigatório.");
        }
        Objects.requireNonNull(engineType, "engineType é obrigatório.");
        Objects.requireNonNull(engineKey, "engineKey é obrigatório.");
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("name do cenário é obrigatório.");
        }
        name = name.trim();
        input = input == null ? Map.of() : Map.copyOf(input);
        expectedOutput = expectedOutput == null ? Map.of() : Map.copyOf(expectedOutput);
        sourceFormat = (sourceFormat == null || sourceFormat.isBlank()) ? "MANUAL" : sourceFormat.trim().toUpperCase();
        Objects.requireNonNull(createdAt, "createdAt é obrigatório.");
        Objects.requireNonNull(updatedAt, "updatedAt é obrigatório.");
    }
}
