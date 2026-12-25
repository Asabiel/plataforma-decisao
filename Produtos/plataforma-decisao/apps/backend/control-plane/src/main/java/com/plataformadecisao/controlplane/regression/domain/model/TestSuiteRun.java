package com.plataformadecisao.controlplane.regression.domain.model;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

/**
 * Registro imutável de uma execução em lote da suíte de regressão (US-020, RN-021).
 */
public record TestSuiteRun(
    String id,
    String engineType,
    String engineKey,
    String target,
    Integer targetVersion,
    String targetChecksumSha256,
    String status,
    int totalScenarios,
    int passedCount,
    int failedCount,
    long durationMs,
    List<TestScenarioRunResult> results,
    String executedBy,
    Instant executedAt
) {
    public static final String STATUS_PASSED = "PASSED";
    public static final String STATUS_FAILED = "FAILED";

    public TestSuiteRun {
        Objects.requireNonNull(id, "id é obrigatório.");
        Objects.requireNonNull(engineType, "engineType é obrigatório.");
        Objects.requireNonNull(engineKey, "engineKey é obrigatório.");
        Objects.requireNonNull(target, "target é obrigatório.");
        Objects.requireNonNull(status, "status é obrigatório.");
        results = results == null ? List.of() : List.copyOf(results);
        Objects.requireNonNull(executedAt, "executedAt é obrigatório.");
    }

    public boolean satisfiesGate(String expectedChecksumSha256) {
        return STATUS_PASSED.equals(status)
            && totalScenarios >= 1
            && failedCount == 0
            && Objects.equals(targetChecksumSha256, expectedChecksumSha256);
    }
}
