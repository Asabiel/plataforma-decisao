package com.plataformadecisao.controlplane.engine.domain.model;

import java.util.List;

/**
 * Resultado paginado de motores no domínio.
 */
public record EnginePage(
    List<DecisionEngine> items,
    int page,
    int size,
    long totalElements,
    int totalPages
) {

    public EnginePage {
        items = items == null ? List.of() : List.copyOf(items);
    }
}
