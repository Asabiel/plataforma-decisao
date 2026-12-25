package com.plataformadecisao.controlplane.regression.domain.model;

import java.util.Map;

/**
 * Resultado individual de um cenário dentro de uma execução da suíte de regressão (US-020).
 */
public record TestScenarioRunResult(
    String scenarioId,
    String scenarioName,
    boolean passed,
    Boolean actualMatched,
    Map<String, Object> expectedOutput,
    Map<String, Object> actualOutput,
    Map<String, String> fieldDiffs,
    String errorMessage
) {
    public TestScenarioRunResult {
        expectedOutput = expectedOutput == null ? Map.of() : Map.copyOf(expectedOutput);
        actualOutput = actualOutput == null ? Map.of() : Map.copyOf(actualOutput);
        fieldDiffs = fieldDiffs == null ? Map.of() : Map.copyOf(fieldDiffs);
    }
}
