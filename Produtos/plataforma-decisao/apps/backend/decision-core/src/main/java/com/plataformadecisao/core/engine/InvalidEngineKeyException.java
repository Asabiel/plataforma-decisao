package com.plataformadecisao.core.engine;

/**
 * Exceção lançada quando o identificador {@code engineKey} viola a regra RN-001.
 */
public class InvalidEngineKeyException extends RuntimeException {

    public static final String ERROR_CODE = "RN-001";

    public InvalidEngineKeyException(String message) {
        super(message);
    }

    public String getCode() {
        return ERROR_CODE;
    }
}
