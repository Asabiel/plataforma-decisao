package com.plataformadecisao.controlplane.governance.domain.model;

import java.util.Objects;
import java.util.Set;

/**
 * Identidade resolvida do ator autenticado (ou X-Actor-Id no perfil local) (US-021, RN-022).
 */
public record ActorPrincipal(
    String actorId,
    String displayName,
    Set<PlatformRole> roles
) {
    public ActorPrincipal {
        if (actorId == null || actorId.isBlank()) {
            throw new IllegalArgumentException("actorId é obrigatório.");
        }
        actorId = actorId.trim();
        displayName = (displayName == null || displayName.isBlank()) ? actorId : displayName.trim();
        roles = roles == null ? Set.of() : Set.copyOf(roles);
    }

    public boolean hasRole(PlatformRole role) {
        Objects.requireNonNull(role);
        return roles.contains(role) || roles.contains(PlatformRole.ADMIN);
    }
}
