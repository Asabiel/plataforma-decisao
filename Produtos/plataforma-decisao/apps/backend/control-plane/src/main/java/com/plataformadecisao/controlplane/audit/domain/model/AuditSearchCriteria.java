package com.plataformadecisao.controlplane.audit.domain.model;

import java.time.Instant;

/**
 * Filtros paginados de busca na trilha de auditoria (US-024).
 */
public record AuditSearchCriteria(
    String engineType,
    String engineKey,
    Integer ruleVersion,
    String variant,
    String correlationId,
    Boolean matched,
    Boolean hasErrors,
    Instant from,
    Instant to,
    int page,
    int size
) {
}
