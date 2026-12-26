package com.plataformadecisao.controlplane.kiedmn.domain.model;

import com.plataformadecisao.core.ml.AppliedModelInfo;
import java.util.List;
import java.util.Objects;

/**
 * Resultado consolidado da simulação no Sandbox DMN do Control Plane (US-011).
 */
public record KieDmnSimulationOutcome(
    String engineKey,
    KieSimulationTarget target,
    Integer ruleVersion,
    KieDmnEvaluationResult evaluationResult,
    List<AppliedModelInfo> appliedModels
) {

    public KieDmnSimulationOutcome(
        String engineKey,
        KieSimulationTarget target,
        Integer ruleVersion,
        KieDmnEvaluationResult evaluationResult
    ) {
        this(engineKey, target, ruleVersion, evaluationResult, List.of());
    }

    public KieDmnSimulationOutcome {
        Objects.requireNonNull(engineKey, "engineKey não pode ser nulo.");
        Objects.requireNonNull(target, "target não pode ser nulo.");
        Objects.requireNonNull(evaluationResult, "evaluationResult não pode ser nulo.");
        appliedModels = appliedModels == null ? List.of() : List.copyOf(appliedModels);
    }
}
