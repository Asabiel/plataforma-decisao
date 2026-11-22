package com.plataformadecisao.controlplane.kiedmn.domain.model;

/**
 * Mensagem estruturada de diagnóstico ou alerta FEEL emitida pelo motor DMN.
 */
public record KieDmnMessage(
    String severity,
    String messageType,
    String sourceId,
    String text
) {
}
