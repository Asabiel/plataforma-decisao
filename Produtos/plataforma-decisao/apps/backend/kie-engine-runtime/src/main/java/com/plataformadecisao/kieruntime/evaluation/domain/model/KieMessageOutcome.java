package com.plataformadecisao.kieruntime.evaluation.domain.model;

/**
 * Mensagem estruturada de diagnóstico ou alerta FEEL retornada na avaliação DMN.
 */
public record KieMessageOutcome(
    String severity,
    String messageType,
    String sourceId,
    String text
) {
}
