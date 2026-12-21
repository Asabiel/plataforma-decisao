package com.plataformadecisao.kieruntime.evaluation.adapter.in.web.dto;

import java.util.List;

/**
 * Resultado individual de uma decisão do DRD retornada pela avaliação síncrona.
 */
public record KieDecisionOutcomeResponse(
    String decisionId,
    String decisionName,
    String status,
    Object result,
    List<String> messages
) {
}
