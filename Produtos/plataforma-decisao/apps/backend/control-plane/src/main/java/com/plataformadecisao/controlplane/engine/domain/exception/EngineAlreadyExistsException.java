package com.plataformadecisao.controlplane.engine.domain.exception;

/**
 * Exceção lançada quando já existe um motor cadastrado com o mesmo engineKey (RN-001).
 */
public class EngineAlreadyExistsException extends RuntimeException {

    public static final String ERROR_CODE = "RN-001";

    public EngineAlreadyExistsException(String engineKey) {
        super("Já existe um motor cadastrado com o engineKey '%s' (RN-001).".formatted(engineKey));
    }

    public String getCode() {
        return ERROR_CODE;
    }
}
