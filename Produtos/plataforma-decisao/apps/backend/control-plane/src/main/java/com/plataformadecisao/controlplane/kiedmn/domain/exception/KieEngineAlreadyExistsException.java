package com.plataformadecisao.controlplane.kiedmn.domain.exception;

/**
 * Exceção lançada quando já existe um motor DMN (KIE) cadastrado com o mesmo engineKey (RN-001, RN-013).
 */
public class KieEngineAlreadyExistsException extends RuntimeException {

    public static final String ERROR_CODE = "KIE_ENGINE_ALREADY_EXISTS";

    public KieEngineAlreadyExistsException(String engineKey) {
        super("Já existe um motor DMN (KIE) cadastrado com o engineKey '%s'.".formatted(engineKey));
    }

    public String getCode() {
        return ERROR_CODE;
    }
}
