package com.plataformadecisao.controlplane.kiedmn.domain.exception;

/**
 * Exceção lançada quando um motor DMN cadastrado ainda não possui rascunho (.dmn) salvo.
 */
public class KieDmnDraftNotFoundException extends RuntimeException {

    public static final String ERROR_CODE = "KIE_DRAFT_NOT_FOUND";

    public KieDmnDraftNotFoundException(String engineKey) {
        super("Rascunho DMN não encontrado para o motor '%s'.".formatted(engineKey));
    }

    public String getCode() {
        return ERROR_CODE;
    }
}
