package com.plataformadecisao.controlplane.publication.domain.model;

import java.util.List;

/**
 * Página de versões publicadas ordenadas de forma decrescente.
 */
public record PublishedVersionsPage(
    List<RuleVersionSummary> items,
    int page,
    int size,
    long totalElements,
    int totalPages
) {

    public PublishedVersionsPage {
        items = items == null ? List.of() : List.copyOf(items);
    }
}
