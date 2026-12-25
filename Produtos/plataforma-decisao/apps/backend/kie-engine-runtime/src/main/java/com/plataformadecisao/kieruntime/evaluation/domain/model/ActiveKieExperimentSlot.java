package com.plataformadecisao.kieruntime.evaluation.domain.model;

import com.plataformadecisao.core.experiment.ExperimentPolicy;
import java.util.Objects;

public record ActiveKieExperimentSlot(
    ExperimentPolicy policy,
    CompiledKieSnapshot championSnapshot,
    CompiledKieSnapshot challengerSnapshot
) {
    public ActiveKieExperimentSlot {
        Objects.requireNonNull(policy, "policy é obrigatória.");
        Objects.requireNonNull(championSnapshot, "championSnapshot é obrigatório.");
        Objects.requireNonNull(challengerSnapshot, "challengerSnapshot é obrigatório.");
    }
}
