package com.plataformadecisao.controlplane.kiedmn.domain.exception;

/**
 * Exceção lançada quando não existe snapshot DMN publicado para a simulação no Sandbox.
 */
public class KieDmnPublishedSnapshotNotFoundException extends RuntimeException {

    public static final String ERROR_CODE = "KIE_SNAPSHOT_NOT_FOUND";

    public KieDmnPublishedSnapshotNotFoundException(String engineKey, Integer versionNumber) {
        super(versionNumber == null
            ? "O motor DMN '%s' ainda não possui versão publicada.".formatted(engineKey)
            : "A versão publicada %d não foi encontrada para o motor DMN '%s'.".formatted(versionNumber, engineKey));
    }

    public String getCode() {
        return ERROR_CODE;
    }
}
