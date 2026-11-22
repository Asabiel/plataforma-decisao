package com.plataformadecisao.controlplane.kiedmn.domain.model;

import java.util.Objects;

/**
 * Resultado consolidado da simulação no Sandbox DMN do Control Plane (US-011).
 */
public record KieDmnSimulationOutcome(
    String engineKey,
    KieSimulationTarget target,
    Integer ruleVersion,
    KieDmnEvaluationResult evaluationResult
) {

    public KieDmnSimulationOutcome {
        Objects.requireNonNull(engineKey, "engineKey não pode ser nulo.");
        Objects.requireNonNull(target, "target não pode ser nulo.");
        Objects.requireNonNull(evaluationResult, "evaluationResult não pode ser nulo.");
    }
}
