package com.plataformadecisao.controlplane.experiment.domain.model;

import com.plataformadecisao.core.experiment.ExperimentMode;
import com.plataformadecisao.core.experiment.ExperimentPolicy;
import com.plataformadecisao.core.experiment.ExperimentStatus;
import java.time.Instant;

/**
 * Agregado de experimento Shadow Mode / Champion-Challenger persistido em {@code experiment_policies} (RN-023).
 */
public record Experiment(
    String id,
    String engineType,
    String engineKey,
    ExperimentMode mode,
    ExperimentStatus status,
    int championVersion,
    int challengerVersion,
    int challengerPercentage,
    String routingKeyField,
    long policyVersion,
    ExperimentDispatch dispatch,
    String createdBy,
    String approvedBy,
    String promotedFromReason,
    Integer promotedVersionNumber,
    Instant createdAt,
    Instant endedAt,
    Long version
) {
    public ExperimentPolicy toPolicy() {
        return new ExperimentPolicy(
            id, engineType, engineKey, mode, championVersion, challengerVersion,
            mode == ExperimentMode.SHADOW ? 0 : challengerPercentage,
            routingKeyField, policyVersion, status
        );
    }

    public Experiment withDispatch(ExperimentDispatch updated) {
        return new Experiment(
            id, engineType, engineKey, mode, status, championVersion, challengerVersion,
            challengerPercentage, routingKeyField, policyVersion, updated,
            createdBy, approvedBy, promotedFromReason, promotedVersionNumber, createdAt, endedAt, version
        );
    }
}
