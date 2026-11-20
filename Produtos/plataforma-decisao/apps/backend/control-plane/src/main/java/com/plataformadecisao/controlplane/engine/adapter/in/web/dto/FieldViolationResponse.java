package com.plataformadecisao.controlplane.engine.adapter.in.web.dto;

/**
 * Detalhe de violação associada a um campo específico em respostas {@code ProblemDetail}.
 */
public record FieldViolationResponse(
    String field,
    String message
) {
}
