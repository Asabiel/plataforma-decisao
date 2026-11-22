package com.plataformadecisao.controlplane.kiedmn.domain.exception;

/**
 * Exceção lançada quando há conflito de controle otimista ao salvar o rascunho DMN.
 */
public class KieDmnDraftConcurrencyException extends RuntimeException {

    public static final String ERROR_CODE = "KIE_DRAFT_CONCURRENCY_CONFLICT";

    public KieDmnDraftConcurrencyException(String engineKey) {
        super("Conflito de concorrência ao atualizar o rascunho DMN de '%s'. Recarregue o rascunho atual."
            .formatted(engineKey));
    }

    public String getCode() {
        return ERROR_CODE;
    }
}
