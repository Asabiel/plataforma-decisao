package com.plataformadecisao.controlplane.kiedmn.domain.exception;

/**
 * Exceção lançada quando há conflito de controle otimista na atualização do motor DMN (KIE).
 */
public class KieEngineConcurrencyException extends RuntimeException {

    public static final String ERROR_CODE = "KIE_ENGINE_CONCURRENCY_CONFLICT";

    public KieEngineConcurrencyException(String engineKey) {
        super("Conflito de concorrência ao atualizar o motor DMN (KIE) '%s'. Recarregue a versão atual e tente novamente."
            .formatted(engineKey));
    }

    public String getCode() {
        return ERROR_CODE;
    }
}
