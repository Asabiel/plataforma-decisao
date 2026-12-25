package com.plataformadecisao.runtime.evaluation.domain.model;

import com.plataformadecisao.core.experiment.ExperimentPolicy;
import java.util.Objects;

/**
 * Slot atômico com política de experimento e snapshots {@code Champion} / {@code Challenger} em memória (US-022, RN-023).
 */
public record ActiveExperimentSlot(
    ExperimentPolicy policy,
    ActiveRuleSnapshot championSnapshot,
    ActiveRuleSnapshot challengerSnapshot
) {
    public ActiveExperimentSlot {
        Objects.requireNonNull(policy, "policy é obrigatória.");
        Objects.requireNonNull(championSnapshot, "championSnapshot é obrigatório.");
        Objects.requireNonNull(challengerSnapshot, "challengerSnapshot é obrigatório.");
    }
}
