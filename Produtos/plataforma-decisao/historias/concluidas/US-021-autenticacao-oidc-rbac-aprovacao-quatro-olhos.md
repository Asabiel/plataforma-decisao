---
id: US-021
epico: EP-006
titulo: "Implementar autenticação OIDC/JWT, RBAC e aprovação 4-olhos (Maker-Checker)"
status: concluida
prioridade: alta
regras_negocio: [RN-006, RN-013, RN-019, RN-020, RN-021, RN-022]
adrs: [ADR-0001, ADR-0005]
atualizado_em: 2026-12-24
tags: [historia, seguranca, oidc, jwt, rbac, maker-checker, governanca, ep-006]
---

# US-021 — Implementar autenticação OIDC/JWT, RBAC e aprovação 4-olhos (Maker-Checker)

> **História Evolutiva em 4 Camadas:** história em `backlog/` com Camadas 1 e 2 refinadas; aguardando Camada 3 (BDD via `garantir-qualidade`) para cumprir o DoR. Consulte [quality-gates.md](../../../../vault/04-qualidade/quality-gates.md).

---

## Camada 1 — Visão de Negócio (`criar-historia-negocio`)

### 1.1 Contexto e Valor de Negócio
No MVP (`US-001`..`US-017`), o `control-plane` opera em rede interna confiável usando apenas o cabeçalho opcional `X-Actor-Id` para registrar autoria. Para ambientes produtivos regulados (financeiro, crédito, seguros e antifraude), isso é insuficiente: é necessário autenticar identidades reais, restringir operações por papel (RBAC) e exigir **segregação de funções (4-olhos / *Maker-Checker*)** antes de alterar regras em produção.

Inspirado na governança de **IBM ODM/ADS** e **GoRules Enterprise**, esta história introduz OIDC/JWT, papéis explícitos e fila de aprovação de mudanças — mantendo modo local opcional desabilitável para não prejudicar desenvolvimento e testes rápidos.

### 1.2 Narrativa da História
- **Como** Aprovador de Risco e Governança (`PER-04`) e Engenheiro de Plataforma / SRE (`PER-02`)
- **Quero** autenticar usuários via OIDC/JWT, aplicar permissões RBAC por papel e exigir aprovação de segunda pessoa distinta para ações críticas (publicação, rollback e ativação de experimentos)
- **Para que** nenhuma alteração chegue a produção sem autoria verificada, autorização formal e revisão independente.

### 1.3 Regras de Negócio Vinculadas
*(Registradas em [regras-negocio.md](../../contexto/regras-negocio.md))*
- `RN-006`: Imutabilidade de versões publicadas preservada durante todo o ciclo de aprovação.
- `RN-013`: Governança aplicada igualmente a motores `NATIVE` e `APACHE_KIE_DMN`.
- `RN-019`, `RN-020`, `RN-021`: Rollback (`US-018`) e publicação (`US-004`/`US-012`) respeitam gates estáticos e de regressão antes da criação/aprovação do `change_request`.
- `RN-022` *(proposta)*: OIDC/JWT + RBAC (`VIEWER`, `AUTHOR`, `APPROVER`, `OPERATOR`, `ADMIN`) quando `APP_SECURITY_ENABLED=true`, compatibilidade `X-Actor-Id` somente quando `false` em perfil local, e proibição absoluta de autoaprovação (`approverId != requesterId`) quando `fourEyesRequired = true`.

### 1.4 Critérios de Aceite de Negócio
- `CA-01` **Autenticação OIDC/JWT:** Com `APP_SECURITY_ENABLED=true`, qualquer endpoint administrativo do `control-plane` (exceto `/actuator/health/**` e `/actuator/prometheus`) exige token JWT válido (`401 Unauthorized` se ausente/expirado/inválido). A identidade do ator (`sub`/`preferred_username`) passa a vir do token, ignorando `X-Actor-Id`.
- `CA-02` **Matriz RBAC clara:**
  - `VIEWER`: consulta motores, versões, diffs, topologia, auditoria e analytics.
  - `AUTHOR`: tudo de `VIEWER` + editar rascunhos, simular no Sandbox, executar análise estática/testes/backtesting e **solicitar** publicação/rollback.
  - `APPROVER`: tudo de `VIEWER` + aprovar/rejeitar `change_requests` criados por **outros** usuários (`PUBLISH`, `ROLLBACK`, `ACTIVATE_EXPERIMENT`, `PROMOTE_EXPERIMENT` e `PROMOTE_BUNDLE`).
  - `OPERATOR`: tudo de `VIEWER` + gerenciar cadastro de motores, conectores (`US-027`), modelos ML (`US-028`), experimentos (`US-022`), configurações GitOps (`US-030`) e políticas de ambiente.
  - `ADMIN`: acesso completo administrativo (ainda sujeito à proibição de autoaprovação em motores com `fourEyesRequired = true`).
- `CA-03` **Fluxo 4-olhos (*Maker-Checker*):** Para motores com `governancePolicy.fourEyesRequired = true`, solicitar `PUBLISH`, `ROLLBACK` (`US-018`), `EXPERIMENT_ACTIVATE` / `PROMOTE_EXPERIMENT` (`US-022`) ou `PROMOTE_BUNDLE` (`US-030`) cria um `change_request` em `PENDING_APPROVAL` (retornando `202 Accepted`) anexando resumo de diff, análise estática (`US-019`) e resultado da suíte de regressão (`US-020`).
- `CA-04` **Bloqueio de autoaprovação e stale draft:** Se o aprovador tiver o mesmo ID do solicitante, a API retorna `403 SELF_APPROVAL_FORBIDDEN`. Se o rascunho/estado do motor tiver mudado desde a solicitação (`expectedDraftVersion` / checksum divergente), a aprovação é bloqueada (`409 CHANGE_REQUEST_STALE`).
- `CA-05` **Execução atômica na aprovação / rejeição auditada:** Ao aprovar, o sistema executa automaticamente a operação solicitada e marca `EXECUTED` (vinculando `resultVersionNumber`). Na rejeição, exige justificativa e marca `REJECTED`. Solicitação pode ser cancelada pelo próprio autor enquanto `PENDING_APPROVAL`.
- `CA-06` **Modo local retrocompatível:** Com `APP_SECURITY_ENABLED=false` (padrão exclusivo do perfil `local`), o sistema continua funcionando com `X-Actor-Id` e testes E2E atuais sem exigir IdP externo. Em perfil `prod`, inicialização falha (*fail-fast*) se `APP_SECURITY_ENABLED=false`.

### 1.5 Escopo, Fora de Escopo e Dependências
- **Inclui:** Resource Server OAuth2/JWT no `control-plane`, RBAC por papel, `governancePolicy.fourEyesRequired`, ciclo de vida de `change_requests` (fila de aprovações no Portal), integração OIDC PKCE no Angular (`angular-oauth2-oidc` ou wrapper nativo) e proteção *fail-fast* em `prod`.
- **Não inclui (fora de escopo desta fatia):** gestão de usuários/senhas dentro da própria plataforma; deploy/configuração do IdP corporativo; autenticação mTLS entre microsserviços (opcional em infra/Service Mesh).
- **Dependências:** `US-004`, `US-012`, `US-018`, `US-019`, `US-020` e integra também `US-022` e `US-030`.

---

## Camada 2 — Refinamento Técnico / Engenharia de Software (`refinar-historia-tecnica`)

### 2.1 Análise de Impacto Arquitetural
- **Decisão Arquitetural / Nova ADR:** **criar `ADR-0005-autenticacao-oidc-rbac-maker-checker.md`** na implementação documentando a integração OIDC/JWT stateless, mapeamento de claims -> roles (`VIEWER`/`AUTHOR`/`APPROVER`/`OPERATOR`/`ADMIN`), proteção *fail-fast* em produção e modelo de `change_requests`.
- **Backend (`control-plane`):**
  - Dependência: `spring-boot-starter-security` + `spring-boot-starter-oauth2-resource-server`.
  - Novo pacote `com.plataformadecisao.controlplane.governance`:
    - `domain/model/`: `PlatformRole`, `ActorPrincipal` (`actorId`, `displayName`, `roles`), `ChangeRequest`, `ChangeRequestType` (`PUBLISH_NATIVE`, `PUBLISH_KIE_DMN`, `ROLLBACK_NATIVE`, `ROLLBACK_KIE_DMN`, `ACTIVATE_EXPERIMENT`, `PROMOTE_EXPERIMENT`, `PROMOTE_BUNDLE`), `ChangeRequestStatus` (`PENDING_APPROVAL`, `APPROVED`, `EXECUTED`, `REJECTED`, `CANCELLED`, `FAILED`), `GovernancePolicy(boolean fourEyesRequired)`.
    - `domain/port/in/`: `CreateChangeRequestUseCase`, `ApproveChangeRequestUseCase`, `RejectChangeRequestUseCase`, `CancelChangeRequestUseCase`, `ListChangeRequestsUseCase`.
    - `domain/port/out/`: `CurrentActorPort`, `ChangeRequestRepositoryPort`, `ChangeRequestExecutorPort` (despacha execução para `RulePublicationService`, `KieDmnPublicationService`, rollback, experimento).
    - `config/SecurityConfig`: condicional `@ConditionalOnProperty("app.security.enabled")` (OAuth2 Resource Server JWT + `@EnableMethodSecurity` com `JwtRoleConverter` configurável por claim `APP_SECURITY_ROLES_CLAIM`, default `realm_access.roles` / `roles`); fallback `LocalHeaderActorAdapter` apenas quando `false`.
    - `config/ProdSecurityGuard`: valida em `@PostConstruct` que perfil `prod` não sobe com `app.security.enabled=false`.
- **Frontend Angular (`apps/frontend/src/app/`):**
  - `core/auth/`: `AuthService` (OIDC Authorization Code + PKCE quando habilitado via `environment`/`/api/v1/auth/config` público), `authInterceptor` (anexa `Bearer <token>`), `authGuard`, `roleGuard`, diretiva estrutural/helper para esconder ações não permitidas (respeitando que a fonte de verdade é sempre o backend).
  - Nova feature lazy `features/approvals/` (`/approvals` e `/approvals/:id`).

### 2.2 Contratos REST (OpenAPI)

| Método e Rota | Request DTO / Query | Response (`2xx`) | Erros (`ProblemDetail`) | Idempotência |
| :--- | :--- | :--- | :--- | :--- |
| `GET /api/v1/auth/config` *(público)* | — | `200 OK` (`{ securityEnabled, issuerUri?, clientId? }`) | — | Sim (`GET`) |
| `GET /api/v1/auth/me` | — | `200 OK` (`{ actorId, displayName, roles[] }`) | `401` | Sim (`GET`) |
| `GET /api/v1/change-requests` | Query: `status?`, `engineType?`, `engineKey?`, `type?`, `page`, `size` | `200 OK` (`PagedResponse<ChangeRequestSummary>`) | `401`, `403` | Sim (`GET`) |
| `GET /api/v1/change-requests/{id}` | — | `200 OK` (`ChangeRequestDetail` com diff/análise/regressão anexos) | `401`, `403`, `404` | Sim (`GET`) |
| `POST /api/v1/change-requests/{id}/approve` | `{ comment? }` + `Idempotency-Key` | `200 OK` (`ChangeRequestDetail` em `EXECUTED`) | `401`, `403 SELF_APPROVAL_FORBIDDEN \| FORBIDDEN`, `409 CHANGE_REQUEST_STALE \| INVALID_STATE` | Sim (`Idempotency-Key`) |
| `POST /api/v1/change-requests/{id}/reject` | `{ reason }` | `200 OK` (`ChangeRequestDetail` em `REJECTED`) | `400`, `401`, `403`, `409 INVALID_STATE` | Sim (estado terminal) |
| `POST /api/v1/change-requests/{id}/cancel` | — | `200 OK` (`ChangeRequestDetail` em `CANCELLED`) | `401`, `403`, `409 INVALID_STATE` | Sim (estado terminal) |

- **Endpoints existentes (`publish`, `rollback`):** quando `fourEyesRequired = true`, retornam `202 Accepted` com `{ changeRequestId, status: "PENDING_APPROVAL" }` e `Location: /api/v1/change-requests/{id}`.

### 2.3 Mensageria Kafka (KRaft)
- **Tópicos:** nenhum novo tópico obrigatório (execução aprovada reaproveita `rules.published.v1`, `kie.rules.published.v1` ou `experiments.policy.v1`).
- **Rastreabilidade no evento:** `publishedBy` carrega `requesterId` e campo opcional `approvedBy` identifica o segundo par de olhos.

### 2.4 Modelagem MongoDB (`plataforma_decisao_db`)
- **Nova coleção `change_requests`:**
  - Campos: `_id`, `engineType`, `engineKey`, `type`, `status`, `requesterId`, `requesterName`, `approverId`, `approverName`, `targetDraftVersion`, `targetChecksumSha256`, `targetRollbackVersion`, `payloadSnapshot` (`Document`), `staticAnalysisSummary`, `regressionRunId`, `reason`, `decisionComment`, `resultVersionNumber`, `failureReason`, `version` (`@Version`), `createdAt`, `decidedAt`.
  - Índices: `{ status: 1, createdAt: -1 }`, `{ engineType: 1, engineKey: 1, status: 1 }`, `{ requesterId: 1, createdAt: -1 }`.
- **Coleções `engines` e `kie_engines`:** subdocumento opcional `governancePolicy: { fourEyesRequired: Boolean }` (default `false`).

### 2.5 Impacto Frontend Angular 22+
- **Rotas:** `/approvals`, `/approvals/:id` (lazy) + proteção `authGuard`/`roleGuard` nas rotas existentes quando `securityEnabled = true`.
- **Menu lateral (`LayoutShellComponent`):** link **"Aprovações"** com contador badge de `PENDING_APPROVAL` para `APPROVER`/`ADMIN`, menu de usuário autenticado e botão *"Sair"*.
- **Tela `/approvals/:id` (`OnPush`, `Signals`):** reutiliza `VersionDiffViewerComponent` (`US-018`), exibe resumo de `staticAnalysisSummary` (`US-019`) e `regressionRun` (`US-020`), desabilita botão *"Aprovar"* com tooltip explicativo quando `actorId === requesterId`.
- **Estados de UX:** `loading`, `empty`, `forbidden` (`403`), `error` (`ProblemDetail`), acessibilidade completa.

### 2.6 Requisitos Não Funcionais (Segurança, Performance, Observabilidade)
- **Segurança:** tokens JWT validados via JWKS com cache e `issuer-uri`; zero armazenamento de segredo de cliente no frontend (apenas PKCE); bloqueio de CSRF em APIs stateless Bearer; `X-Actor-Id` ignorado sempre que `APP_SECURITY_ENABLED=true`; CORS restrito por variável `APP_CORS_ALLOWED_ORIGINS`.
- **Performance:** validação JWT local em memória (`< 1 ms`) sem chamada ao IdP por requisição.
- **Observabilidade:** logs estruturados com `actorId`, `roles`, `changeRequestId` e `correlationId` (nunca logar token JWT); counters `plataforma_decisao_change_requests_total` (tags `type`, `status`) e `plataforma_decisao_auth_denied_total`.

### 2.7 Decomposição em Tarefas Técnicas
- [ ] **Backend Domain/Application:** Criar pacote `governance` com `PlatformRole`, `ChangeRequest`, `GovernancePolicy`, portas e serviço de aprovação/rejeição/cancelamento com bloqueio `SELF_APPROVAL_FORBIDDEN` e checagem de staleness.
- [ ] **Backend Adapters (Security/Web/Mongo):** Configurar `SecurityConfig` OAuth2 Resource Server JWT + `ProdSecurityGuard` + `JwtRoleConverter`; criar `change_requests` e índices; expor `/api/v1/auth/**` e `/api/v1/change-requests/**`; integrar `ChangeApprovalGatePort` em `publish`/`rollback`.
- [ ] **Frontend Angular:** Implementar `core/auth/` (PKCE + interceptor + guards) e feature `features/approvals/` com diff/análise/regressão embutidos.
- [ ] **Testes Unitários / Mutação / Integração / E2E:** Testes de segurança `@WebMvcTest` cobrindo `401`, `403`, autoaprovação e staleness; Testcontainers MongoDB validando concorrência otimista na aprovação dupla simultânea; PITest `>= 80%`; Vitest/StrykerJS `>= 75%`; Playwright E2E com mock de papéis `AUTHOR` vs `APPROVER`.
- [ ] **Documentação / ADR / Sync:** Criar `ADR-0005-autenticacao-oidc-rbac-maker-checker.md`, atualizar `contratos-rest-control-plane.md`, promover `RN-022` para `ativa` e atualizar `CHANGELOG.md`.

---

## Camada 3 — Qualidade e Casos de Teste BDD (`garantir-qualidade`)

### 3.1 Cenários BDD (Gherkin)
```gherkin
Funcionalidade: Autenticação OIDC/JWT, RBAC e aprovação 4-olhos (Maker-Checker)

  Cenário: CT-01 - Exigência de JWT quando APP_SECURITY_ENABLED=true
    Dado que app.security.enabled=true no control-plane
    Quando uma requisição sem token acessa GET /api/v1/engines
    Então a API retorna 401 Unauthorized mantendo /actuator/health e /api/v1/auth/config públicos

  Cenário: CT-02 - RBAC restringe ação por papel JWT
    Dado um usuário autenticado apenas com papel VIEWER
    Quando tenta criar ou alterar um motor ou aprovar um change_request
    Então a API retorna 403 Forbidden com ProblemDetail

  Cenário: CT-03 - Fluxo 4-olhos cria change_request PENDING_APPROVAL
    Dado um motor com governancePolicy.fourEyesRequired=true
    Quando o autor "alice" solicita publicação ou rollback
    Então a API retorna 202 Accepted com Location /api/v1/change-requests/{id} em status PENDING_APPROVAL

  Cenário: CT-04 - Proibição absoluta de autoaprovação
    Dado um change_request criado por "alice"
    Quando "alice" tenta aprovar a própria solicitação (mesmo com papel APPROVER/ADMIN)
    Então a API retorna 403 Forbidden com código SELF_APPROVAL_FORBIDDEN

  Cenário: CT-05 - Aprovação por usuário distinto executa a operação e grava approvedBy
    Dado um change_request PENDING_APPROVAL criado por "alice" com checksum atual válido
    Quando "bob" (APPROVER) aprova a solicitação
    Então a operação é executada gerando versão publicada com publishedBy="alice" e approvedBy="bob" e status=EXECUTED

  Cenário: CT-06 - Detecção de solicitação desatualizada (stale draft)
    Dado um change_request PENDING_APPROVAL sobre draftVersion=1
    Quando o rascunho é alterado para draftVersion=2 antes da aprovação
    Então a tentativa de aprovação retorna 409 Conflict com código CHANGE_REQUEST_STALE

  Cenário: CT-07 - Fail-fast em perfil prod com segurança desligada
    Dado o perfil Spring "prod" ativo com app.security.enabled=false
    Quando o contexto de aplicação inicializa
    Então ProdSecurityGuard aborta a inicialização com erro explícito
```

### 3.2 Matriz de Rastreabilidade
| Regra (`RN`) | Critério (`CA`) | Caso BDD (`CT`) | Camada de Teste Automatizado |
| :--- | :--- | :--- | :--- |
| `RN-022` | `CA-01`, `CA-02` | `CT-01`, `CT-02` | `@WebMvcTest` (`GovernanceSecurityControllerTest`) |
| `RN-006`, `RN-019`, `RN-022` | `CA-03`, `CA-04`, `CA-05` | `CT-03`, `CT-04`, `CT-05`, `CT-06` | Unitário (`ChangeRequestManagementServiceTest`) + Testcontainers `Onda1GovernanceIT` + Playwright E2E |
| `RN-022` | `CA-06` | `CT-07` | Unitário (`ProdSecurityGuardTest`) |

### 3.3 Alvos de Qualidade e Mutação
- **PITest:** `controlplane.governance.{domain,application}.*` `>= 80%`.
- **StrykerJS / Playwright:** `core/auth/**` e `features/approvals/{data,models}` `>= 75%` e jornada E2E fila + bloqueio autoaprovação + aprovação.

---

## Camada 4 — Registro de Entrega e Sincronização (`escrever-documentacao`)

> *A ser preenchida ao concluir implementação, testes e validação local.*


---

## Camada 4 — Evidências de Implementação e Qualidade (DoD — `2026-12-24`)

- **Escopo entregue:** [ADR-0005](../../contexto/adrs/ADR-0005-autenticacao-oidc-rbac-maker-checker.md), `spring-boot-starter-security-oauth2-resource-server` (`OidcSecurityConfig` + `PermissiveLocalSecurityConfig` + `ProdSecurityGuard` *fail-fast* em `prod`), `ChangeRequest` 4-olhos (`AuthController`, `ChangeRequestController`, `ChangeRequestManagementService`, `ControlPlaneChangeRequestExecutorAdapter` estampando `approvedBy` em snapshots publicados e revertidos), `core/auth/` e `features/approvals/` (`/approvals`, `/approvals/:id` com autoaprovação desabilitada e badge no `LayoutShellComponent`).
- **Qualidade:** Pureza hexagonal `HEXAGONAL_PURITY_OK`; Maven `.\mvnw.cmd verify` **`426/426`** (incluindo `GovernanceSecurityControllerTest` e `Onda1GovernanceIT` validando `202 Accepted`, `403 SELF_APPROVAL_FORBIDDEN`, `EXECUTED` e `approvedBy="bob"`); PITest `control-plane` **`82%`**; Vitest **`164/164`**; StrykerJS focado **`77.33%`** (`core/auth` **`80.25%`**, `auth.guard.ts` `100%`, `change-requests-api.service.ts` `100%`); Playwright E2E **`16/16`**; smoke live `control-plane` `UP` (`/actuator/health`, `/api/v1/auth/config`, `/api/v1/auth/me`, `/api/v1/change-requests`).
- **RN promovida:** `RN-022` → `ativa`.
