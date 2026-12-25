---
id: ADR-0005
titulo: Autenticação OIDC/JWT, RBAC e Fluxo 4-Olhos (Maker-Checker)
status: aceita
data: 2026-12-24
decisores: Engenharia Plataforma de Decisão
relacionado: [US-021, RN-022, EP-006]
---

# ADR-0005 — Autenticação OIDC/JWT, RBAC e Fluxo 4-Olhos (Maker-Checker)

## Contexto

Até a Onda 0, o Control Plane confiava exclusivamente no cabeçalho `X-Actor-Id` para auditoria de publicações e alterações de regras. Em ambientes corporativos e produtivos, esse modelo é insuficiente para:

- Garantir autenticidade da identidade do operador/autor/aprovador.
- Segregar funções entre visualização (`VIEWER`), autoria (`AUTHOR`), aprovação (`APPROVER`), operação de motores (`OPERATOR`) e administração (`ADMIN`).
- Impedir que o mesmo autor publique ou faça rollback de uma mudança crítica sem revisão independente (princípio dos 4 olhos / Maker-Checker).

## Decisão

1. **Spring Security 7.2 / Spring Boot 4.2 OAuth2 Resource Server** (`spring-boot-starter-security-oauth2-resource-server`) em modo stateless (`SessionCreationPolicy.STATELESS`).
2. **Dois modos explícitos por configuração (`app.security.enabled`):**
   - `true` (`OidcSecurityConfig`): valida JWT via `issuer-uri`, extrai papéis configuráveis via `app.security.roles-claim` (suportando claims aninhadas como `realm_access.roles`), aplica RBAC estrito por rota e método HTTP, e **ignora completamente o cabeçalho `X-Actor-Id`**.
   - `false` (`PermissiveLocalSecurityConfig`): exclusivo para desenvolvimento local/testes de slice, mantém `X-Actor-Id` apenas para simular múltiplos atores localmente.
3. **Fail-fast em produção (`ProdSecurityGuard`):** o Control Plane aborta a inicialização (`IllegalStateException`) se o perfil `prod` estiver ativo com `app.security.enabled=false`.
4. **Fluxo 4-Olhos (`ChangeRequest`):** motores com `policies.governancePolicy.fourEyesRequired = true` redirecionam `POST .../publish` e `POST .../versions/{v}/rollback` para criação de uma `ChangeRequest` (`202 Accepted` + `Location: /api/v1/change-requests/{id}`).
5. **Anti-autoaprovação no domínio:** `ChangeRequestManagementService.approve(...)` bloqueia `requesterId.equalsIgnoreCase(approver.actorId())` com `403 SELF_APPROVAL_FORBIDDEN`, mesmo que o usuário possua `APPROVER` ou `ADMIN`.
6. **Validação de frescor (staleness):** antes de executar uma aprovação, `ControlPlaneChangeRequestExecutorAdapter.isStillFresh(...)` compara `draftVersion` e checksum SHA-256 (ou `latestPublishedVersion` para rollback).
7. **Estampagem de auditoria:** snapshots publicados/revertidos via 4-olhos registram `approvedBy` no snapshot imutável (`RuleSnapshot` / `KieDmnSnapshot`).

## Consequências

- **Positivas:** conformidade auditável, compatibilidade com qualquer IdP OIDC (Keycloak, Entra ID, Okta, Auth0), zero impacto para desenvolvedores locais e compatibilidade retroativa com contratos existentes (`policies` possui default seguro `false`).
- **Atenções operacionais:** em produção, `APP_SECURITY_ENABLED=true`, `APP_SECURITY_OIDC_ISSUER_URI`, `APP_SECURITY_OIDC_CLIENT_ID` e `APP_SECURITY_ROLES_CLAIM` tornam-se obrigatórios.
- **Testes `@WebMvcTest`:** slices legados devem importar `PermissiveLocalSecurityConfig` para manter filtros servlet (como `CorrelationIdFilter`) ativos sem exigir JWT.
