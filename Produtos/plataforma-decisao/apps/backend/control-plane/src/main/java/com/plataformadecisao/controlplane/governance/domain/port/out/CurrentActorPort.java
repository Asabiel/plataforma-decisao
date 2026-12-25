package com.plataformadecisao.controlplane.governance.domain.port.out;

import com.plataformadecisao.controlplane.governance.domain.model.ActorPrincipal;

/**
 * Resolve o ator atual a partir do token JWT (OIDC ativo) ou de {@code X-Actor-Id} (perfil local).
 */
public interface CurrentActorPort {

    ActorPrincipal resolveCurrentActor(String optionalHeaderActorId);
}
