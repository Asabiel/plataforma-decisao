package com.plataformadecisao.controlplane.kiedmn.domain.exception;

/**
 * Exceção lançada quando o motor DMN (KIE) solicitado não é encontrado.
 */
public class KieEngineNotFoundException extends RuntimeException {

    public static final String ERROR_CODE = "KIE_ENGINE_NOT_FOUND";

    public KieEngineNotFoundException(String engineKey) {
        super("Motor DMN (KIE) '%s' não encontrado.".formatted(engineKey));
    }

    public String getCode() {
        return ERROR_CODE;
    }
}
