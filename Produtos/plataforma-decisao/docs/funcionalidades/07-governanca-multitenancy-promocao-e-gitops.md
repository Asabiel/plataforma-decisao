---
tipo: documentacao-capacidade
camada: docs-produto
projeto: plataforma-decisao
status: ativo
atualizado_em: 2026-12-30
epicos: [EP-006, EP-009]
historias: [US-021, US-030]
regras_negocio: [RN-001, RN-006, RN-007, RN-013, RN-014, RN-021, RN-022, RN-031]
adrs: [ADR-0005, ADR-0012]
tags: [funcionalidades, seguranca, oidc, jwt, rbac, maker-checker, quatro-olhos, multi-tenancy, promocao, gitops]
---

# 7. Governança Corporativa, Multi-Tenancy, Promoção e GitOps

---

## 1. Visão Geral e Escopo da Capacidade

Prepara a plataforma para operação corporativa multi-squad e multi-ambiente (**DEV → HML → PRD**) com **autenticação OIDC/JWT**, **segregação de funções (RBAC + aprovação 4-olhos)**, **isolamento lógico por tenant**, **promoção criptograficamente assinada** e **integração declarativa GitOps**.

- **Personas atendidas:** Aprovador de Mudanças / Compliance (`PER-03`), Administrador de Plataforma (`PER-02`) e Analista de Regras (`PER-01`).
- **Módulos envolvidos:** `decision-core` (`tenant`, `promotion`), `control-plane` (`governance`, `tenant`, `promotion`, `gitops`), runtimes (filtro `tenantId` em Kafka/heartbeats) e Portal Angular (`/approvals`, `/tenants`, `/promotions`, `/gitops`).

---

## 2. Fluxo Arquitetural

```mermaid
flowchart LR
    IdP["IdP OIDC / JWT<br/>(Keycloak · Entra ID · Okta)"] -->|"Bearer JWT + Roles + Tenants"| CP["Control Plane<br/>(Spring Security 7.2)"]
    UI["Portal Angular<br/>(X-Tenant-Id · /approvals /tenants)"] -->|"REST + JWT"| CP
    Git["Repositório Git<br/>(Webhook HMAC-SHA256)"] -->|"POST /gitops/webhooks/{id}"| CP
    CP -->|"TenantContextFilter<br/>(fail-closed em prod)"| DB[("MongoDB 8<br/>(índices compostos tenantId)")]
    CP -->|"Ed25519 / HMAC-SHA256<br/>(export/import)"| Bundle["Pacote de Promoção<br/>(DEV → HML → PRD)"]
```

---

## 3. Detalhamento das Funcionalidades

### 3.1 Autenticação OIDC/JWT e Matriz RBAC (`US-021`, `ADR-0005`, `RN-022`)

Substitui cabeçalhos autodeclarados por autenticação criptográfica padronizada em ambientes corporativos.

- **Spring Security 7.2 OAuth2 Resource Server (`STATELESS`):**
  - **`app.security.enabled = true` (`OidcSecurityConfig`):** valida JWT via `APP_SECURITY_OIDC_ISSUER_URI`, extrai papéis de `APP_SECURITY_ROLES_CLAIM` (suportando claims aninhadas como `realm_access.roles`), aplica RBAC por rota/método HTTP e **ignora completamente `X-Actor-Id`**.
  - **`app.security.enabled = false` (`PermissiveLocalSecurityConfig`):** restrito a desenvolvimento local e testes de slice, mantendo `X-Actor-Id` para simular múltiplos atores.
- **Proteção *fail-fast* (`ProdSecurityGuard`):** o `control-plane` **aborta o startup** (`IllegalStateException`) se o perfil `prod` subir com `app.security.enabled=false`.
- **Papéis RBAC suportados:** `VIEWER` (consulta), `AUTHOR` (edição de rascunhos/cenários), `APPROVER` (aprovação/rejeição 4-olhos), `OPERATOR` (operação de runtimes/experimentos/topologia) e `ADMIN` (gestão de tenants, GitOps e administração plena).
- **Descoberta para o Portal:** `GET /api/v1/auth/config` expõe `securityEnabled`, `issuerUri` e `clientId`; `GET /api/v1/auth/me` retorna identidade e papéis efetivos (`401` sem token quando habilitado).

### 3.2 Fluxo 4-Olhos (*Maker-Checker*) (`/approvals`) (`US-021`, `ADR-0005`, `RN-022`)

Impede que uma única pessoa altere e coloque em produção uma regra crítica sem revisão independente.

- **Ativação por motor:** `governancePolicy.fourEyesRequired = true` redireciona operações sensíveis — **publicação**, **rollback**, **ativação/promoção de experimentos** e **promoção de bundles** — para a criação de uma `ChangeRequest` (`202 Accepted` + `Location: /api/v1/change-requests/{id}`).
- **Anti-autoaprovação no domínio:** `ChangeRequestManagementService.approve(...)` bloqueia `requesterId.equalsIgnoreCase(approver.actorId())` com **`403 SELF_APPROVAL_FORBIDDEN`**, mesmo que o usuário tenha papel `APPROVER` ou `ADMIN`.
- **Validação de frescor (*staleness*):** antes de executar a aprovação, `ControlPlaneChangeRequestExecutorAdapter.isStillFresh(...)` confere `draftVersion` e `checksumSha256` (ou `latestPublishedVersion` em rollback); qualquer alteração concorrente retorna **`409 CHANGE_REQUEST_STALE`**.
- **Ciclo completo e auditoria:** suporta `approve`, `reject` (com justificativa obrigatória `reason`) e `cancel` (pelo solicitante ou `ADMIN`). Snapshots efetivados via 4-olhos gravam permanentemente `approvedBy`.

### 3.3 Multi-Tenancy Lógico Isolado (`/tenants`) (`US-030`, `ADR-0012`, `RN-031`)

Permite compartilhar a plataforma entre múltiplas squads ou unidades de negócio com segregação estrita e 100% de retrocompatibilidade.

- **Value Object `TenantId`:** identificador `kebab-case`, com constante **`default`**. O tenant `"default"` não pode ser desativado.
- **Migração automática idempotente (`DefaultTenantMigrationRunner`):** no startup, garante o registro `"default"`, preenche `tenantId = "default"` em documentos legados e migra índices únicos para **índices compostos iniciando em `tenantId`** nas coleções operacionais (`engines`, `rule_drafts`, `rule_snapshots`, `kie_engines`, `kie_drafts`, `kie_snapshots`, `data_connectors`).
- **Isolamento *fail-closed* (`TenantContextFilter`):** lê `X-Tenant-Id`; quando `app.security.enabled=true`, valida o tenant contra as claims JWT e responde **`403 TENANT_ACCESS_DENIED`** se não autorizado (**nunca** caindo silenciosamente em `"default"`).
- **Propagação ponta a ponta:** o seletor de tenant no cabeçalho do Portal salva a escolha na sessão e recarrega os dados para evitar mistura visual; os runtimes incluem `tenantId` no heartbeat e filtram mensagens Kafka por `(tenantId, engineKey)` com fallback retrocompatível para `"default"`.

### 3.4 Promoção Multi-Ambiente Assinada (`/promotions`) (`US-030`, `ADR-0012`, `RN-031`)

Promove snapshots homologados entre ambientes (`DEV → HML → PRD`) sem reedição manual de regras.

- **Exportação assinada (`POST /api/v1/{base}/{engineKey}/versions/{v}/export-bundle`):** gera manifesto JSON canônico assinado via **`Ed25519`** (preferencial) ou **`HMAC-SHA256`** (`PromotionBundleCrypto`), acompanhado de `checksumSha256`, `signingKeyId` e lista explícita de dependências (`requiredConnectorKeys`, `requiredMlModelRefs`).
- **Importação verificada (`POST /api/v1/promotions/import`):**
  - Valida integridade (`422 CHECKSUM_MISMATCH`), assinatura criptográfica (`422 SIGNATURE_INVALID`) e existência prévia de todas as dependências no tenant destino (`422 MISSING_BUNDLE_DEPENDENCY`).
  - Suporta `Idempotency-Key` e dois modos: **`AS_DRAFT`** ou **`PROMOTE`** (respeitando 4-olhos via `ChangeRequest` tipo `PROMOTE_BUNDLE` quando ativo).
  - Histórico rastreável em `GET /api/v1/promotions/history` (`promotion_bundles`).

### 3.5 GitOps Declarativo e Repositórios Satélites Portal-First (`/gitops`) (`US-030`, `ADR-0012`, `RN-031`)

Integra o ciclo de vida das regras com pipelines Git sem abrir brecha para sobrescrever versões publicadas.

- **Configuração segura (`GET`/`PUT /api/v1/gitops/configs/{tenantId}`, `ADMIN`):** valida `repositoryUrl` via `SsrfUrlValidator` e armazena exclusivamente o nome da variável de ambiente do segredo (**`webhookSecretEnvVarName`**) — nunca o segredo literal.
- **Webhook seguro e idempotente (`POST /api/v1/gitops/webhooks/{configId}`):**
  - Verifica header `X-Hub-Signature-256` (`sha256=<hex>`) em **tempo constante** (`401 INVALID_WEBHOOK_SIGNATURE`).
  - Garante idempotência por `commitSha` (`DUPLICATE_IGNORED`) com histórico em `gitops_sync_runs`.
  - Aplica artefatos **exclusivamente como `DRAFT` ou `ChangeRequest`** — nunca sobrescreve versões `PUBLISHED` (`RN-006`).
- **Repositórios Satélites Oficiais de Produção (Portal-First):** os repositórios [Asabiel/motor-exemplo](https://github.com/Asabiel/motor-exemplo) (`NATIVE` / `engine-runtime`) e [Asabiel/motor-exemplo-dm](https://github.com/Asabiel/motor-exemplo-dm) (`APACHE_KIE_DMN` / `kie-engine-runtime`) mantêm exclusivamente configuração declarativa de runtime/K8s (AKS/EKS) com validação de CI em `scripts/validate-values.mjs`, conforme matriz anti-drift em [repositorios-exemplo-producao.md](../repositorios-exemplo-producao.md).

---

## 4. Referência Técnica Consolidada

### 4.1 Endpoints REST (`control-plane :8080`)

| Método | Rota | Descrição |
| :--- | :--- | :--- |
| `GET` | `/api/v1/auth/config` · `/api/v1/auth/me` | Config pública OIDC e identidade/papéis do principal |
| `GET` | `/api/v1/change-requests[/{id}]` | Fila e detalhe de aprovações 4-olhos |
| `POST` | `/api/v1/change-requests/{id}/{approve\|reject\|cancel}` | Decisão sobre solicitação pendente |
| `GET` / `POST` / `PATCH` | `/api/v1/tenants[/{tenantId}]` | Gestão de tenants lógicos (`ADMIN`) |
| `POST` | `/api/v1/{engines\|kie-engines}/{engineKey}/versions/{v}/export-bundle` | Exporta pacote assinado (`Ed25519` / `HMAC-SHA256`) |
| `POST` / `GET` | `/api/v1/promotions/import` · `/history` | Importação verificada (`Idempotency-Key`) e histórico |
| `GET` / `PUT` | `/api/v1/gitops/configs/{tenantId}` | Config declarativa GitOps (`ADMIN`) |
| `GET` / `POST` | `/api/v1/gitops/sync-runs` · `/webhooks/{configId}` | Histórico e webhook HMAC-SHA256 idempotente |

### 4.2 Coleções MongoDB e Principais Variáveis

- **Coleções:** `change_requests`, `tenants`, `promotion_bundles`, `gitops_configs`, `gitops_sync_runs`.
- **Variáveis-chave:** `APP_SECURITY_ENABLED` (`false`), `APP_SECURITY_ROLES_CLAIM`, `APP_SECURITY_OIDC_ISSUER_URI`, `APP_SECURITY_OIDC_CLIENT_ID`, `APP_DEFAULT_TENANT_ID` (`default`), `APP_TENANT_STRICT_JWT_CLAIM` (`true`), `APP_ENVIRONMENT_NAME` (`DEV`), `APP_PROMOTION_SIGNATURE_ALGORITHM` (`HMAC_SHA256` \| `Ed25519`), `APP_PROMOTION_HMAC_SECRET`, `APP_PROMOTION_ED25519_PRIVATE_KEY`, `APP_PROMOTION_ED25519_PUBLIC_KEY`, `APP_PROMOTION_SIGNING_KEY_ID`.

### 4.3 Principais Erros (`ProblemDetail` — RFC 9457)

| Status | `code` | Gatilho |
| :--- | :--- | :--- |
| `401` | `INVALID_WEBHOOK_SIGNATURE` (ou sem JWT) | Token JWT ausente/inválido ou HMAC GitOps inválido |
| `403` | `FORBIDDEN` / `SELF_APPROVAL_FORBIDDEN` / `TENANT_ACCESS_DENIED` | Papel insuficiente, autoaprovação ou tenant não permitido no JWT |
| `409` | `CHANGE_REQUEST_STALE` / `INVALID_STATE` / `TENANT_ALREADY_EXISTS` | Mudança concorrente após abertura, transição inválida ou duplicidade |
| `422` | `CHECKSUM_MISMATCH` / `SIGNATURE_INVALID` / `MISSING_BUNDLE_DEPENDENCY` / `INVALID_GITOPS_CONFIG` | Bundle adulterado, assinatura inválida, dependência ausente ou URL GitOps bloqueada |

---

## 5. Rastreabilidade e Navegação

- **ADRs:** [ADR-0005](../../contexto/adrs/ADR-0005-autenticacao-oidc-rbac-maker-checker.md), [ADR-0012](../../contexto/adrs/ADR-0012-multi-tenancy-logico-promocao-assinada-e-gitops.md)
- **Histórias:** [US-021](../../historias/concluidas/US-021-autenticacao-oidc-rbac-aprovacao-quatro-olhos.md), [US-030](../../historias/concluidas/US-030-promocao-multi-ambiente-multi-tenancy-gitops.md)
- **Satélites:** [repositorios-exemplo-producao.md](../repositorios-exemplo-producao.md)
- **Navegação:** [← 6. Auditoria LGPD, Trace & Decision Analytics](./06-auditoria-lgpd-trace-e-decision-analytics.md) · [README principal](../../README.md) · [Próxima: 8. Operação, Observabilidade & Continuidade K8s →](./08-operacao-observabilidade-e-continuidade-k8s.md)
