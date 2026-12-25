package com.plataformadecisao.controlplane.audit.domain.model;

import java.util.List;

/**
 * Página de registros de auditoria.
 */
public record AuditPage(
    List<DecisionAuditEntry> items,
    int page,
    int size,
    long totalElements,
    int totalPages
) {
}
