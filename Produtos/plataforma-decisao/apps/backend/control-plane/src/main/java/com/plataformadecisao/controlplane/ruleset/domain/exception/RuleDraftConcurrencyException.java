package com.plataformadecisao.controlplane.ruleset.domain.exception;

/**
 * Exceção lançada quando ocorre conflito de versão otimista ao salvar um rascunho de regras.
 */
public class RuleDraftConcurrencyException extends RuntimeException {

    public static final String ERROR_CODE = "OPTIMISTIC_LOCK_CONFLICT";

    public RuleDraftConcurrencyException(String engineKey) {
        super("Conflito de concorrência otimista ao salvar o rascunho do motor '%s'.".formatted(engineKey));
    }

    public String getCode() {
        return ERROR_CODE;
    }
}
