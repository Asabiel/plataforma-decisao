package com.plataformadecisao.core.engine;

/**
 * Exceção lançada quando o contrato de entrada/saída do motor é inválido.
 */
public class InvalidEngineContractException extends RuntimeException {

    public static final String CODE_CONTRACT_SIZE = "RN-002";
    public static final String CODE_DUPLICATE_FIELD = "DUPLICATE_CONTRACT_FIELD";
    public static final String CODE_INVALID_FIELD = "INVALID_CONTRACT_FIELD";

    private final String code;
    private final String field;

    public InvalidEngineContractException(String code, String field, String message) {
        super(message);
        this.code = code;
        this.field = field;
    }

    public static InvalidEngineContractException contractSizeViolation(String field, String message) {
        return new InvalidEngineContractException(CODE_CONTRACT_SIZE, field, message);
    }

    public static InvalidEngineContractException duplicateField(String field, String message) {
        return new InvalidEngineContractException(CODE_DUPLICATE_FIELD, field, message);
    }

    public static InvalidEngineContractException invalidField(String field, String message) {
        return new InvalidEngineContractException(CODE_INVALID_FIELD, field, message);
    }

    public String getCode() {
        return code;
    }

    public String getField() {
        return field;
    }
}
