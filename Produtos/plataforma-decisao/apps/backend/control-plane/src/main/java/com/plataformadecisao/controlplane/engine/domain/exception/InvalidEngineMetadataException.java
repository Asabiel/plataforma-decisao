package com.plataformadecisao.controlplane.engine.domain.exception;

/**
 * Exceção lançada quando metadados ou parâmetros de consulta do motor são inválidos.
 */
public class InvalidEngineMetadataException extends RuntimeException {

    public static final String ERROR_CODE = "VALIDATION_ERROR";

    private final String field;

    public InvalidEngineMetadataException(String field, String message) {
        super(message);
        this.field = field;
    }

    public String getCode() {
        return ERROR_CODE;
    }

    public String getField() {
        return field;
    }
}
