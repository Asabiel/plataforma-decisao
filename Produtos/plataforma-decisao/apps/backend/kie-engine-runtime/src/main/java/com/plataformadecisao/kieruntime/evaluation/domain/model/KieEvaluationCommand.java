package com.plataformadecisao.kieruntime.evaluation.domain.model;

import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Comando de avaliação síncrona de um modelo DMN pré-compilado.
 */
public record KieEvaluationCommand(
    Map<String, Object> input,
    List<String> decisionNames,
    String routingKey,
    String correlationId
) {

    public KieEvaluationCommand(Map<String, Object> input, List<String> decisionNames) {
        this(input, decisionNames, null, null);
    }

    public KieEvaluationCommand {
        Objects.requireNonNull(input, "input é obrigatório.");
        if (decisionNames == null || decisionNames.isEmpty()) {
            decisionNames = List.of();
        } else {
            decisionNames = decisionNames.stream()
                .filter(Objects::nonNull)
                .map(String::trim)
                .filter(name -> !name.isEmpty())
                .toList();
        }
    }
}
