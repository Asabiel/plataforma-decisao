package com.plataformadecisao.controlplane.sandbox.domain.model;

import com.plataformadecisao.core.evaluation.EvaluationResult;
import com.plataformadecisao.core.ml.AppliedModelInfo;
import java.util.List;
import java.util.Objects;

/**
 * Resultado consolidado da simulação no Sandbox com metadados do alvo avaliado.
 */
public record SimulationOutcome(
    String engineKey,
    SimulationTarget target,
    Integer ruleVersion,
    EvaluationResult evaluationResult,
    List<AppliedModelInfo> appliedModels
) {

    public SimulationOutcome(
        String engineKey,
        SimulationTarget target,
        Integer ruleVersion,
        EvaluationResult evaluationResult
    ) {
        this(engineKey, target, ruleVersion, evaluationResult, List.of());
    }

    public SimulationOutcome {
        Objects.requireNonNull(engineKey, "O engineKey do resultado de simulação é obrigatório.");
        Objects.requireNonNull(target, "O alvo da simulação é obrigatório.");
        Objects.requireNonNull(evaluationResult, "O resultado da avaliação é obrigatório.");
        appliedModels = appliedModels == null ? List.of() : List.copyOf(appliedModels);
    }
}
