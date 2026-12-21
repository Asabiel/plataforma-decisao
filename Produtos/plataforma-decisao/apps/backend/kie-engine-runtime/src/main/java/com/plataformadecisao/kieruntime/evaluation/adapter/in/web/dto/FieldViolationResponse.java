package com.plataformadecisao.kieruntime.evaluation.adapter.in.web.dto;

/**
 * Violação de campo retornada na propriedade {@code errors} de respostas {@code ProblemDetail}.
 */
public record FieldViolationResponse(String field, String message) {
}
