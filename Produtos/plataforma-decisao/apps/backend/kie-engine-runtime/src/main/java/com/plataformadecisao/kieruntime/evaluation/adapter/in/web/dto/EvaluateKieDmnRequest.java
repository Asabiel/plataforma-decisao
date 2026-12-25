package com.plataformadecisao.kieruntime.evaluation.adapter.in.web.dto;

import jakarta.validation.constraints.NotNull;
import java.util.List;
import java.util.Map;

/**
 * Payload de entrada da avaliação síncrona no {@code kie-engine-runtime}.
 */
public record EvaluateKieDmnRequest(
    @NotNull(message = "O objeto 'input' é obrigatório.")
    Map<String, Object> input,
    List<String> decisionNames,
    String routingKey
) {
    public EvaluateKieDmnRequest(Map<String, Object> input, List<String> decisionNames) {
        this(input, decisionNames, null);
    }
}
