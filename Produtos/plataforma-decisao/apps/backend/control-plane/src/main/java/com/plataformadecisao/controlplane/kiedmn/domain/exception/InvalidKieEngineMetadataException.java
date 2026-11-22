package com.plataformadecisao.controlplane.kiedmn.domain.exception;

/**
 * Exceção lançada quando metadados ou parâmetros de consulta de um motor DMN (KIE) são inválidos.
 */
public class InvalidKieEngineMetadataException extends RuntimeException {

    public static final String ERROR_CODE = "INVALID_KIE_ENGINE_METADATA";

    private final String field;

    public InvalidKieEngineMetadataException(String field, String message) {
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
