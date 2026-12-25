package com.plataformadecisao.kieruntime.ml.domain.exception;

public class KieMlModelNotReadyException extends RuntimeException {

    private final String code = "ML_MODEL_NOT_READY";

    public KieMlModelNotReadyException(String message) {
        super(message);
    }

    public String getCode() {
        return code;
    }
}
