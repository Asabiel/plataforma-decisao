package com.plataformadecisao.runtime.ml.domain.exception;

/**
 * Exceção lançada quando um modelo ML obrigatório ({@code failClosed=true}) não está carregado ou tem checksum inválido (US-028, RN-029).
 */
public class MlModelNotReadyException extends RuntimeException {

    private final String code = "ML_MODEL_NOT_READY";

    public MlModelNotReadyException(String message) {
        super(message);
    }

    public String getCode() {
        return code;
    }
}
