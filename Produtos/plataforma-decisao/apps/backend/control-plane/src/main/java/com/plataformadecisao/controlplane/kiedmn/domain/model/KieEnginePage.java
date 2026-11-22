package com.plataformadecisao.controlplane.kiedmn.domain.model;

import java.util.List;

/**
 * Página de resultado de motores DMN (KIE).
 */
public record KieEnginePage(
    List<KieEngine> items,
    int page,
    int size,
    long totalElements,
    int totalPages
) {

    public KieEnginePage {
        items = items == null ? List.of() : List.copyOf(items);
    }
}
