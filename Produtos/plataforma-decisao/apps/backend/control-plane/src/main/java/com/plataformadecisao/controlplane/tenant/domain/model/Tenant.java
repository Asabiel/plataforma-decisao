package com.plataformadecisao.controlplane.tenant.domain.model;

import com.plataformadecisao.core.tenant.TenantId;
import java.time.Instant;
import java.util.Objects;

/**
 * Agregado lógico representando um tenant isolado da plataforma (US-030, RN-031).
 */
public record Tenant(
    String id,
    TenantId tenantId,
    String displayName,
    String description,
    boolean active,
    Long version,
    Instant createdAt,
    Instant updatedAt
) {

    public Tenant {
        Objects.requireNonNull(tenantId, "tenantId não pode ser nulo");
        if (displayName == null || displayName.isBlank()) {
            throw new IllegalArgumentException("displayName do tenant não pode ser vazio.");
        }
        displayName = displayName.trim();
        description = description == null ? "" : description.trim();
    }

    public Tenant withActive(boolean newActive, Instant now) {
        return new Tenant(id, tenantId, displayName, description, newActive, version, createdAt, now);
    }
}
