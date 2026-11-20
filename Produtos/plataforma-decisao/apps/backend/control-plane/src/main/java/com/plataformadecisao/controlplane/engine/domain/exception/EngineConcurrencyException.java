package com.plataformadecisao.controlplane.engine.domain.exception;

/**
 * Exceção lançada quando há conflito de controle otimista na atualização do motor.
 */
public class EngineConcurrencyException extends RuntimeException {

    public static final String ERROR_CODE = "OPTIMISTIC_LOCK_CONFLICT";

    public EngineConcurrencyException(String engineKey) {
        super("Conflito de concorrência ao atualizar o motor '%s'. Recarregue a versão atual e tente novamente."
            .formatted(engineKey));
    }

    public String getCode() {
        return ERROR_CODE;
    }
}
