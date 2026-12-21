package com.plataformadecisao.kieruntime.evaluation.domain.model;

import java.util.List;

/**
 * Resultado individual de uma decisão do DRD avaliada em memória.
 */
public record KieDecisionOutcome(
    String decisionId,
    String decisionName,
    String status,
    Object result,
    List<String> messages
) {

    public KieDecisionOutcome {
        messages = messages == null ? List.of() : List.copyOf(messages);
    }
}
