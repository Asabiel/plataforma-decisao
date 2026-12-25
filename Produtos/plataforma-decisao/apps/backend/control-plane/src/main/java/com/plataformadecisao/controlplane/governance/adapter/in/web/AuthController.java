package com.plataformadecisao.controlplane.governance.adapter.in.web;

import com.plataformadecisao.controlplane.governance.domain.model.ActorPrincipal;
import com.plataformadecisao.controlplane.governance.domain.port.out.CurrentActorPort;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Endpoints públicos de descoberta de autenticação e consulta do principal atual (US-021).
 */
@RestController
@RequestMapping("/api/v1/auth")
@Tag(name = "Auth", description = "Configuração OIDC e identidade do usuário atual")
public class AuthController {

    private final boolean securityEnabled;
    private final String issuerUri;
    private final String clientId;
    private final CurrentActorPort currentActorPort;

    public AuthController(
        @Value("${app.security.enabled:false}") boolean securityEnabled,
        @Value("${app.security.oidc.issuer-uri:}") String issuerUri,
        @Value("${app.security.oidc.client-id:}") String clientId,
        CurrentActorPort currentActorPort
    ) {
        this.securityEnabled = securityEnabled;
        this.issuerUri = issuerUri;
        this.clientId = clientId;
        this.currentActorPort = currentActorPort;
    }

    public record AuthConfigResponse(boolean securityEnabled, String issuerUri, String clientId) {
    }

    @GetMapping("/config")
    @Operation(summary = "Retorna configuração pública de autenticação (endpoint aberto)")
    public ResponseEntity<AuthConfigResponse> config() {
        return ResponseEntity.ok(new AuthConfigResponse(
            securityEnabled,
            securityEnabled && !issuerUri.isBlank() ? issuerUri : null,
            securityEnabled && !clientId.isBlank() ? clientId : null
        ));
    }

    @GetMapping("/me")
    @Operation(summary = "Retorna identidade e papéis RBAC do usuário atual")
    public ResponseEntity<ActorPrincipal> me(
        @RequestHeader(name = "X-Actor-Id", required = false) String actorHeader
    ) {
        return ResponseEntity.ok(currentActorPort.resolveCurrentActor(actorHeader));
    }
}
