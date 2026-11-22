package com.plataformadecisao.controlplane.kiedmn.domain.model;

/**
 * Resultado de diagnóstico do runtime Apache KIE DMN embarcado.
 */
public record KieDmnRuntimeStatus(
    boolean ready,
    String kieVersion,
    String message
) {
}
