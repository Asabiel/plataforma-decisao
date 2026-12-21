package com.plataformadecisao.kieruntime.evaluation.domain.exception;

/**
 * Lançada quando uma avaliação síncrona chega antes de qualquer snapshot DMN válido ser pré-compilado (HTTP 503).
 */
public class KieEngineNotReadyException extends RuntimeException {

    public static final String ERROR_CODE = "ENGINE_NOT_READY";

    public KieEngineNotReadyException(String engineKey) {
        super("Motor DMN '%s' ainda não carregou nenhuma versão publicada válida em memória.".formatted(engineKey));
    }

    public String getCode() {
        return ERROR_CODE;
    }
}
