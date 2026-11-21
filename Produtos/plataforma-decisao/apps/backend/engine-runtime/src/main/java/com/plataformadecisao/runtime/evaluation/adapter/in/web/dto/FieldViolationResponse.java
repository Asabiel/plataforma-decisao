package com.plataformadecisao.runtime.evaluation.adapter.in.web.dto;

/**
 * Detalhe de violação de campo incluído em respostas {@code ProblemDetail}.
 */
public record FieldViolationResponse(
    String field,
    String message
) {
}
