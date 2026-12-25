package com.plataformadecisao.runtime.evaluation.adapter.in.web.dto;

import jakarta.validation.constraints.NotNull;
import java.util.Map;

/**
 * Payload JSON de entrada para avaliação síncrona no runtime isolado.
 */
public record EvaluateRequest(
    @NotNull(message = "O objeto 'input' é obrigatório.")
    Map<String, Object> input,
    String routingKey
) {
    public EvaluateRequest(Map<String, Object> input) {
        this(input, null);
    }
}
