package com.plataformadecisao.core.experiment;

import java.util.Objects;

/**
 * Política imutável de experimento carregada nos runtimes e validada segundo RN-023.
 */
public record ExperimentPolicy(
    String experimentId,
    String engineType,
    String engineKey,
    ExperimentMode mode,
    int championVersion,
    int challengerVersion,
    int challengerPercentage,
    String routingKeyField,
    long policyVersion,
    ExperimentStatus status
) {

    public ExperimentPolicy {
        if (experimentId == null || experimentId.isBlank()) {
            throw new IllegalArgumentException("experimentId é obrigatório.");
        }
        if (engineType == null || engineType.isBlank()) {
            throw new IllegalArgumentException("engineType é obrigatório.");
        }
        if (engineKey == null || engineKey.isBlank()) {
            throw new IllegalArgumentException("engineKey é obrigatório.");
        }
        mode = Objects.requireNonNull(mode, "mode é obrigatório.");
        status = Objects.requireNonNull(status, "status é obrigatório.");
        if (championVersion < 1) {
            throw new IllegalArgumentException("championVersion deve ser >= 1.");
        }
        if (challengerVersion < 1) {
            throw new IllegalArgumentException("challengerVersion deve ser >= 1.");
        }
        if (championVersion == challengerVersion) {
            throw new IllegalArgumentException("challengerVersion deve ser diferente de championVersion.");
        }
        if (mode == ExperimentMode.SHADOW && challengerPercentage != 0) {
            throw new IllegalArgumentException("No modo SHADOW, challengerPercentage deve ser 0.");
        }
        if (status == ExperimentStatus.ACTIVE && mode == ExperimentMode.SPLIT && (challengerPercentage < 1 || challengerPercentage > 99)) {
            throw new IllegalArgumentException("No modo SPLIT, challengerPercentage deve estar entre 1 e 99.");
        }
        if (policyVersion < 1) {
            throw new IllegalArgumentException("policyVersion deve ser >= 1.");
        }
        routingKeyField = (routingKeyField == null || routingKeyField.isBlank()) ? null : routingKeyField.trim();
    }
}
