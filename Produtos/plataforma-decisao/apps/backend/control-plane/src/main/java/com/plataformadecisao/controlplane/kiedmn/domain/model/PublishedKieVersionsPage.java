package com.plataformadecisao.controlplane.kiedmn.domain.model;

import java.util.List;
import java.util.Objects;

/**
 * Página imutável de versões DMN publicadas ordenadas de forma decrescente.
 */
public record PublishedKieVersionsPage(
    List<KieDmnVersionSummary> items,
    int page,
    int size,
    long totalElements,
    int totalPages
) {

    public PublishedKieVersionsPage {
        Objects.requireNonNull(items, "items é obrigatório.");
        items = List.copyOf(items);
    }
}
