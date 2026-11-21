package com.plataformadecisao.controlplane.publication.domain.exception;

/**
 * Exceção lançada quando se tenta publicar um rascunho sem regras ativas e válidas (RN-006).
 */
public class EmptyRuleSetPublicationException extends RuntimeException {

    public static final String ERROR_CODE = "RN-006";

    public EmptyRuleSetPublicationException(String engineKey) {
        super(
            "Não é possível publicar o motor '%s': o rascunho precisa ter ao menos 1 regra ativa e válida (RN-006)."
                .formatted(engineKey)
        );
    }

    public String getCode() {
        return ERROR_CODE;
    }
}
