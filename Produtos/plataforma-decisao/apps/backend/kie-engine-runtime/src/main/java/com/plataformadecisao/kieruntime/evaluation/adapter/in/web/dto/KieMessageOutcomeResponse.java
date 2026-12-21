package com.plataformadecisao.kieruntime.evaluation.adapter.in.web.dto;

/**
 * Mensagem estruturada de diagnóstico ou alerta FEEL retornada pelo Apache KIE.
 */
public record KieMessageOutcomeResponse(
    String severity,
    String messageType,
    String sourceId,
    String text
) {
}
