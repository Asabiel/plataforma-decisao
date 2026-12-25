package com.plataformadecisao.controlplane.publication.domain.exception;

/**
 * Exceção lançada ao tentar executar rollback para a própria versão publicada mais recente (RN-019).
 */
public class RollbackSameVersionException extends RuntimeException {

    private static final String CODE = "ROLLBACK_SAME_VERSION";

    public RollbackSameVersionException(String engineKey, int versionNumber) {
        super("Não é possível executar rollback do motor '%s' para a própria versão ativa mais recente (v%d) (RN-019)."
            .formatted(engineKey, versionNumber));
    }

    public String getCode() {
        return CODE;
    }
}
