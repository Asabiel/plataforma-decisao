package com.plataformadecisao.controlplane.engine.adapter.in.web.dto;

import java.util.List;

/**
 * Envelope padrão de paginação para consultas de coleções REST.
 */
public record PagedResponse<T>(
    List<T> items,
    int page,
    int size,
    long totalElements,
    int totalPages
) {
}
