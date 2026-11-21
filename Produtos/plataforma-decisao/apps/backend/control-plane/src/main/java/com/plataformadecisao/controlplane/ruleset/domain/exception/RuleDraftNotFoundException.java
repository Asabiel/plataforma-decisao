package com.plataformadecisao.controlplane.ruleset.domain.exception;

/**
 * Exceção lançada quando o motor existe mas ainda não possui rascunho de regras salvo.
 */
public class RuleDraftNotFoundException extends RuntimeException {

    public static final String ERROR_CODE = "DRAFT_NOT_FOUND";

    public RuleDraftNotFoundException(String engineKey) {
        super("Nenhum rascunho de regras encontrado para o motor '%s'.".formatted(engineKey));
    }

    public String getCode() {
        return ERROR_CODE;
    }
}
