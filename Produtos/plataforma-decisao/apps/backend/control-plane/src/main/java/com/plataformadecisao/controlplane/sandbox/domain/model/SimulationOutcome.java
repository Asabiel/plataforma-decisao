package com.plataformadecisao.controlplane.sandbox.domain.model;

import com.plataformadecisao.core.evaluation.EvaluationResult;
import java.util.Objects;

/**
 * Resultado consolidado da simulação no Sandbox com metadados do alvo avaliado.
 */
public record SimulationOutcome(
    String engineKey,
    SimulationTarget target,
    Integer ruleVersion,
    EvaluationResult evaluationResult
) {

    public SimulationOutcome {
        Objects.requireNonNull(engineKey, "O engineKey do resultado de simulação é obrigatório.");
        Objects.requireNonNull(target, "O alvo da simulação é obrigatório.");
        Objects.requireNonNull(evaluationResult, "O resultado da avaliação é obrigatório.");
    }
}
