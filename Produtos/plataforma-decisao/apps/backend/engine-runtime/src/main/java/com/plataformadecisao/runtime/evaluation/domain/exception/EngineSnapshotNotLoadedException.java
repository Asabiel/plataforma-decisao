package com.plataformadecisao.runtime.evaluation.domain.exception;

/**
 * Exceção lançada quando a instância ainda não possui nenhum snapshot publicado ativo em memória (503).
 */
public class EngineSnapshotNotLoadedException extends RuntimeException {

    public static final String ERROR_CODE = "ENGINE_NOT_READY";

    public EngineSnapshotNotLoadedException(String engineKey) {
        super(
            "Instância do motor '%s' saudável, porém sem versão publicada carregada em memória no momento."
                .formatted(engineKey)
        );
    }

    public String getCode() {
        return ERROR_CODE;
    }
}
