package com.plataformadecisao.controlplane.engine.domain.exception;

/**
 * Exceção lançada quando o motor solicitado não é encontrado.
 */
public class EngineNotFoundException extends RuntimeException {

    public static final String ERROR_CODE = "ENGINE_NOT_FOUND";

    public EngineNotFoundException(String engineKey) {
        super("Motor de decisão '%s' não encontrado.".formatted(engineKey));
    }

    public String getCode() {
        return ERROR_CODE;
    }
}
