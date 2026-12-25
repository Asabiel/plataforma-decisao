package com.plataformadecisao.controlplane.experiment.domain.port.out;

/**
 * Promove uma versão {@code challengerVersion} criando novo snapshot imutável {@code vN+1}
 * (compatível com RN-006 e RN-019) e verifica existência de versões/política 4-olhos.
 */
public interface ExperimentEnginePort {
    boolean engineExists(String engineType, String engineKey);
    boolean versionExists(String engineType, String engineKey, int versionNumber);
    boolean isFourEyesRequired(String engineType, String engineKey);
    int promoteVersion(
        String engineType,
        String engineKey,
        int challengerVersion,
        String experimentId,
        String reason,
        String actorId,
        String approvedBy,
        String correlationId
    );
}
