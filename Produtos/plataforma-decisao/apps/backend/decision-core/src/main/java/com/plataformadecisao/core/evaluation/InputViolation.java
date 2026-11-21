package com.plataformadecisao.core.evaluation;

import java.util.Objects;

/**
 * Violação individual de campo de entrada detectada durante a validação do payload contra o contrato.
 */
public record InputViolation(String field, String message) {

    public InputViolation {
        field = Objects.requireNonNull(field, "O nome do campo da violação é obrigatório.").trim();
        message = Objects.requireNonNull(message, "A mensagem da violação é obrigatória.").trim();
    }
}
