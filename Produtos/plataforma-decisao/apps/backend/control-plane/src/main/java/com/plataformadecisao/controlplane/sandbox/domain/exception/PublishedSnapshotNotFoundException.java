package com.plataformadecisao.controlplane.sandbox.domain.exception;

/**
 * Exceção de domínio lançada quando a simulação em target PUBLISHED não encontra snapshot publicado.
 */
public class PublishedSnapshotNotFoundException extends RuntimeException {

    public static final String CODE = "SNAPSHOT_NOT_FOUND";

    public PublishedSnapshotNotFoundException(String engineKey, Integer versionNumber) {
        super(versionNumber == null
            ? "O motor '%s' ainda não possui versão publicada.".formatted(engineKey)
            : "A versão publicada %d não foi encontrada para o motor '%s'.".formatted(versionNumber, engineKey));
    }

    public String getCode() {
        return CODE;
    }
}
