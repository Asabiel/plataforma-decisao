package com.plataformadecisao.controlplane.kiedmn.adapter.in.web.dto;

/**
 * DTO de mensagem estruturada de diagnóstico ou alerta FEEL retornada pelo Apache KIE.
 */
public record KieDmnMessageResponse(
    String severity,
    String messageType,
    String sourceId,
    String text
) {
}
