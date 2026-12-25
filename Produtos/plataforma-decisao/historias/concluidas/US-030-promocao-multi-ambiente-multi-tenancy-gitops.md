---
id: US-030
epico: EP-009
titulo: "Suportar multi-tenancy lógico, pacotes de promoção assinados (DEV→HML→PRD) e GitOps"
status: concluida
prioridade: media
regras_negocio: [RN-001, RN-006, RN-007, RN-013, RN-014, RN-021, RN-022, RN-031]
adrs: [ADR-0001, ADR-0002, ADR-0003, ADR-0004, ADR-0005, ADR-0012]
atualizado_em: 2026-12-25
tags: [historia, multi-tenancy, promocao-ambientes, gitops, assinatura, governanca, ep-009]
---

# US-030 — Suportar multi-tenancy lógico, pacotes de promoção assinados (DEV→HML→PRD) e GitOps

> **História Concluída:** Camadas 1–4 completas e verificadas em `EP-009` (`Onda 4`). Consulte [quality-gates.md](../../../../vault/04-qualidade/quality-gates.md).

---

## Camada 1 — Visão de Negócio (`criar-historia-negocio`)

### 1.1 Contexto e Valor de Negócio
Em organizações com múltiplas squads/unidades de negócio (Crédito PF, Crédito PJ, Seguros, Antifraude) e múltiplos ambientes isolados (`DEV`, `HML`, `PRD`), duas lacunas aparecem rapidamente: (1) falta de isolamento lógico por squad/domínio (*workspaces/tenants*), e (2) ausência de um fluxo seguro para promover uma versão aprovada de `DEV → HML → PRD` sem redigitar regras manualmente nem perder rastreabilidade em Git.

Inspirado em **GoRules**, **IBM ADS** e **Camunda 8**, esta história adiciona **multi-tenancy lógico retrocompatível**, **pacotes de promoção assinados criptograficamente** e **sincronização declarativa GitOps**.

### 1.2 Narrativa da História
- **Como** Engenheiro de Plataforma / SRE (`PER-02`) e Aprovador de Risco e Governança (`PER-04`)
- **Quero** segregar motores por `tenantId`, exportar/importar pacotes de decisão assinados entre ambientes (`DEV → HML → PRD`) e sincronizar definições com um repositório Git
- **Para que** squads trabalhem de forma isolada e promoções entre ambientes sejam reprodutíveis, verificáveis e integradas a pipelines de engenharia.

### 1.3 Regras de Negócio Vinculadas
*(Registradas em [regras-negocio.md](../../contexto/regras-negocio.md))*
- `RN-001`, `RN-006`, `RN-007`, `RN-013`, `RN-014`: Preserva chaves `kebab-case`, imutabilidade, isolamento runtime, segregação `NATIVE`/`APACHE_KIE_DMN` e validações de segurança DMN.
- `RN-021`, `RN-022`: Importação/promoção respeita RBAC e aprovação 4-olhos quando `fourEyesRequired = true`.
- `RN-031` *(ativa)*: Todo recurso lógico pertence a exatamente `1` `tenantId` (default `"default"` retrocompatível), impedindo vazamento cross-tenant; pacotes de promoção são assinados (`Ed25519` ou `HMAC-SHA256`) + `checksumSha256` e rejeitados se adulterados; sync GitOps gera/aplica apenas `DRAFT` ou `change_request`, nunca sobrescrevendo versão `PUBLISHED`.

### 1.4 Critérios de Aceite de Negócio
- `CA-01` **Multi-tenancy lógico retrocompatível:** Cadastro de `tenants` (`tenantId` em `kebab-case`, ex.: `credito-pj`, `seguros`). Dados e rotas existentes sem tenant explícito continuam operando no tenant `"default"`. A unicidade de motor passa a ser `(tenantId, engineType, engineKey)`. Um usuário sem acesso ao `tenant-B` recebe `403`/`404` ao tentar ler ou alterar recursos de `tenant-B`.
- `CA-02` **Exportação de pacote de promoção assinado:** Permite exportar uma versão publicada (`NATIVE` ou `APACHE_KIE_DMN`) como pacote JSON imutável (`.pd-bundle.json`) contendo manifesto (`sourceEnv`, `tenantId`, `engineType`, `engineKey`, `versionNumber`, `exportedAt`, `exportedBy`), contrato, regra/DMN, cenários de regressão opcionais (`US-020`), `checksumSha256` e assinatura criptográfica (`Ed25519` ou `HMAC-SHA256`).
- `CA-03` **Importação verificada em ambiente destino:** Ao importar o pacote em `HML`/`PRD`, o sistema verifica assinatura criptográfica, checksum e compatibilidade de contrato/engineType. Pacotes adulterados são rejeitados (`422 SIGNATURE_INVALID`). Quando válido, importa como novo `DRAFT` **ou** abre `change_request` de promoção (`US-021` quando `fourEyesRequired = true`), preservando `RN-006` e gerando versão sequencial própria no destino com metadado `promotedFrom: { env, versionNumber, bundleId }`.
- `CA-04` **Sincronização GitOps declarativa:** Configura integração por tenant/motor com repositório Git (exportando `.dmn`/`.json`/contratos/cenários ao publicar em diretório estruturado `tenants/<tenantId>/<engineType>/<engineKey>/`, e disparando importação de PR/branch como `DRAFT` ou `change_request` via webhook autenticado com assinatura HMAC).
- `CA-05` **Segurança operacional:** Chaves privadas de assinatura e tokens Git residem exclusivamente em Secrets/env vars (nunca no MongoDB nem nos pacotes exportados).

### 1.5 Escopo, Fora de Escopo e Dependências
- **Inclui:** CRUD de `tenants`, propagação de `tenantId` (com migração idempotente default `"default"`), exportação/importação de `PromotionBundle` assinado e adaptador de sincronização GitOps (webhook + export declarativo).
- **Não inclui (fora de escopo desta fatia):** bancos MongoDB físicos separados por tenant (*database-per-tenant*); deploy automático de infraestrutura K8s via ArgoCD/Flux (apenas artefatos de regras no Git).
- **Dependências:** `US-004`, `US-012`, `US-020` (cenários opcionais no bundle) e **`US-021`** (JWT claims de tenant, RBAC e `change_request` de promoção).

---

## Camada 2 — Refinamento Técnico / Engenharia de Software (`refinar-historia-tecnica`)

### 2.1 Análise de Impacto Arquitetural
- **Decisão Arquitetural / Nova ADR:** **criar `ADR-0012-multi-tenancy-logico-promocao-assinada-gitops.md`** detalhando a estratégia *shared-database / discriminated-collection* com `tenantId`, migração retrocompatível `"default"`, formato canônico do `PromotionBundle` (`Ed25519` preferencial para verificação assimétrica `DEV -> HML -> PRD` sem compartilhar chave privada!) e webhook GitOps.
- **Propagação de `tenantId` (`control-plane`):**
  - `TenantContextHolder` preenchido a partir de claim JWT `tenant_ids`/`tenant_id` (`US-021`) + header `X-Tenant-Id` (validado contra as claims quando `APP_SECURITY_ENABLED=true`; default `"default"` quando ausente em modo local).
  - **Migração idempotente no startup:** script/runner seta `tenantId: "default"` em documentos legados sem o campo e atualiza índices compostos únicos `(tenantId, engineKey)` nas coleções existentes (`engines`, `kie_engines`, `rule_drafts`, `kie_drafts`, `rule_snapshots`, `kie_snapshots`, `runtime_instances`, etc.).
- **Runtimes (`engine-runtime` e `kie-engine-runtime`):**
  - Nova variável opcional `TENANT_ID` (default `"default"`), enviada no heartbeat e filtrada junto ao `ENGINE_KEY` (`RN-007` estendido para `(tenantId, engineKey)`). Zero MongoDB nos runtimes.
- **Novos subpacotes no `control-plane`:**
  - `tenant/`: CRUD de `tenants` (`ADMIN`).
  - `promotion/`: `PromotionBundleSigner` (`Ed25519` / `HMAC-SHA256` via `APP_PROMOTION_SIGNING_PRIVATE_KEY` / `APP_PROMOTION_TRUSTED_PUBLIC_KEYS`), `ExportPromotionBundleUseCase`, `ImportPromotionBundleUseCase`.
  - `gitops/`: `GitRepositoryPort` (adaptador HTTP GitHub/GitLab API ou CLI-free REST), webhook `POST /api/v1/gitops/webhooks/{configId}` validando assinatura HMAC (`X-Hub-Signature-256` / equivalente).

### 2.2 Contratos REST (OpenAPI)

| Método e Rota | Request DTO / Query | Response (`2xx`) | Erros (`ProblemDetail`) | Idempotência |
| :--- | :--- | :--- | :--- | :--- |
| `POST /api/v1/tenants` *(ADMIN)* | `{ tenantId, name, description? }` | `201 Created` | `400`, `409 TENANT_ALREADY_EXISTS`, `422` | Não |
| `GET /api/v1/tenants` | Query: `page`, `size` | `200 OK` (`PagedResponse<TenantResponse>`) | `403` | Sim (`GET`) |
| `POST /api/v1/{base}/{engineKey}/versions/{versionNumber}/export-bundle` *(base: `engines` \| `kie-engines`)* | `{ includeScenarios?: boolean }` | `200 OK` (`PromotionBundle` JSON assinado) | `404`, `403` | Sim (read-only) |
| `POST /api/v1/promotions/import` | `{ bundle: PromotionBundle, mode: AS_DRAFT \| PROMOTE }` + `Idempotency-Key` | `201 Created` (draft/versão) ou `202 Accepted` (`changeRequestId` se 4-olhos) | `400`, `403`, `409 IDEMPOTENCY_CONFLICT`, `422 SIGNATURE_INVALID \| CHECKSUM_MISMATCH \| DMN_SECURITY_VIOLATION` | Sim (`Idempotency-Key`) |
| `GET /api/v1/promotions/history` | Query: `engineKey?`, `page`, `size` | `200 OK` (`PagedResponse<PromotionHistoryResponse>`) | `403` | Sim (`GET`) |
| `PUT /api/v1/gitops/configs/{tenantId}` *(ADMIN/OPERATOR)* | `{ repositoryUrl, branch, basePath, authEnvVarName, webhookSecretEnvVarName, syncOnPublish }` | `200 OK` | `422 INVALID_GITOPS_CONFIG` | Sim |
| `POST /api/v1/gitops/webhooks/{configId}` | Payload push/PR + signature HMAC | `202 Accepted` | `401 INVALID_WEBHOOK_SIGNATURE`, `404` | Sim (`commitSha`) |

### 2.3 Mensageria Kafka (KRaft)
- **Tópicos:** mantém tópicos existentes adicionando campo opcional `tenantId` (default `"default"`) no envelope `1.0` e header Kafka `tenantId` — **100% retrocompatível** com mensagens e consumidores legados (`US-004`..`US-028`).
- **Tópicos futuros opcionais por tenant:** estratégia configurável para isolamento físico se um tenant exigir throughput dedicado (fora do padrão inicial).

### 2.4 Modelagem MongoDB (`plataforma_decisao_db`)
- **Nova coleção `tenants`:** `{ _id, tenantId (unique), name, description, active, createdAt, updatedAt }`.
- **Nova coleção `promotion_bundles`:** `{ _id (bundleId), tenantId, engineType, engineKey, direction (EXPORT|IMPORT), sourceEnv, targetEnv, sourceVersion, resultingVersion, checksumSha256, signatureAlgorithm, keyId, verified, actorId, createdAt }`. Índices: `{ tenantId: 1, engineType: 1, engineKey: 1, createdAt: -1 }`, `{ _id: 1 }`.
- **Nova coleção `gitops_sync_configs`:** `{ _id, tenantId (unique), repositoryUrl, branch, basePath, authEnvVarName, webhookSecretEnvVarName, syncOnPublish, lastCommitSha, lastSyncStatus, lastSyncAt }`.
- **Migração transversal em coleções existentes e evoluções `EP-006..EP-009`:** campo `tenantId` (default `"default"`) + atualização de índices únicos para iniciar por `tenantId` em **todas** as coleções com escopo de motor/domínio: `engines`, `kie_engines`, `rule_drafts`, `kie_drafts`, `rule_snapshots`, `kie_snapshots`, `runtime_instances`, `test_scenarios`, `test_scenario_runs`, `change_requests`, `experiment_policies`, `shadow_comparisons`, `backtest_jobs`, `backtest_results`, `decision_audit_logs`, `decision_analytics_rollups`, `drift_alerts`, `data_connectors`, `ml_models`, `ml_model_versions` e `ai_authoring_audit` (ex.: `{ tenantId: 1, engineKey: 1 }` para `engines`/`kie_engines`; `{ tenantId: 1, engineType: 1, engineKey: 1, instanceId: 1 }` para `runtime_instances`).

### 2.5 Impacto Frontend Angular 22+
- **Seletor de Tenant** no cabeçalho (`LayoutShellComponent`) persistido em Signal/estado de sessão (oculto ou fixado em `"default"` se usuário tiver apenas `1` tenant), enviando `X-Tenant-Id` via `tenantInterceptor`.
- **Novas rotas lazy:** `/admin/tenants`, `/promotions` (exportar/importar `.pd-bundle.json`, histórico e status de assinatura) e `/admin/gitops`.
- **Estados de UX:** `loading`, `empty`, alerta claro em `SIGNATURE_INVALID`, acessibilidade completa (`OnPush`, `Signals`).

### 2.6 Requisitos Não Funcionais (Segurança, Performance, Observabilidade)
- **Segurança:** isolamento *fail-closed* (nunca cair em `"default"` se `X-Tenant-Id` não autorizado for informado); assinatura `Ed25519` preferencial (chave pública em `HML`/`PRD`, privada apenas em `DEV`/`HML`); webhook GitOps validado via comparação *constant-time* (`MessageDigest.isEqual`); segredos somente via env vars/Secrets; revalidação anti-XXE (`RN-014`) ao importar bundle DMN.
- **Performance:** índices compostos iniciando por `tenantId` garantem zero *collection scan* cross-tenant.
- **Observabilidade:** `plataforma_decisao_promotions_total` (`direction`, `verified`, `engineType`), `plataforma_decisao_gitops_sync_total` (`status`) e logs estruturados sempre incluindo `tenantId`.

### 2.7 Decomposição em Tarefas Técnicas
- [x] **Backend Core & Migração Multi-Tenant:** Criar `TenantId` (`kebab-case`) em `decision-core`, `TenantContextHolder`/`TenantContextFilter` *fail-closed*, `DefaultTenantMigrationRunner` idempotente `"default"` e atualização de índices MongoDB compostos (incluindo `idx_*_tenant_engine_version_desc`).
- [x] **Backend Promoção Assinada:** Criar pacote `promotion` com `CryptoPromotionBundleSignerAdapter` (`Ed25519`/`HMAC-SHA256`), export/import verificado e integração com `ChangeRequestType.PROMOTE_BUNDLE` (`US-021`).
- [x] **Backend GitOps:** Criar pacote `gitops` com anti-SSRF, env var name check e webhook HMAC constant-time idempotente por `commitSha`.
- [x] **Backend Runtimes:** Adicionar `tenantId` (default `"default"`) no heartbeat e filtro `(tenantId, engineKey)` nos consumers Kafka.
- [x] **Frontend Angular:** Seletor de tenant + `tenantInterceptor`, telas lazy `/tenants`, `/promotions` e `/gitops`.
- [x] **Testes Unitários / Mutação / Integração / E2E:** `TenantPromotionCoreTest`, `TenantPromotionGitOpsServicesTest`, `Onda4DecisionIntelligenceMultiTenantIT`, 6 ITs legados atualizados para índices compostos, PITest `>= 80%`, Vitest/StrykerJS `80.69%` (`core/tenant` `75%`, `promotions` `79.49%`, `tenants` `86.67%`, `gitops` `75%`), Playwright E2E `19/19` e smoke live sobre volume MongoDB real.
- [x] **Documentação / ADR / Sync:** Criada [ADR-0012](../../contexto/adrs/ADR-0012-multi-tenancy-logico-promocao-assinada-e-gitops.md), contratos REST atualizados, `RN-031` promovida para `ativa` e `CHANGELOG.md` atualizado.

---

## Camada 3 — Qualidade e Casos de Teste BDD (`garantir-qualidade`)

### 3.1 Cenários BDD (PT-BR)
- **`CT-01` — Retrocompatibilidade `"default"` e isolamento lógico cross-tenant (CA-01, RN-031):**
  - **Dado** dois tenants `tenant-a` e `tenant-b` cadastrados (além de `"default"`)
  - **Quando** crio um motor de mesma `engineKey` em ambos
  - **Então** ambos coexistem sem conflito de índice único e leituras/alterações com `X-Tenant-Id: tenant-a` não enxergam recursos de `tenant-b` (`404`), preservando requisições legadas sem header no tenant `"default"`.
- **`CT-02` — Fail-closed de tenant via JWT (CA-01, RN-022, RN-031):**
  - **Dado** `app.security.enabled=true` e token JWT contendo apenas `tenant_id: "tenant-a"`
  - **Quando** o cliente envia `X-Tenant-Id: tenant-b`
  - **Então** o `TenantContextFilter` rejeita a requisição com `403 TENANT_ACCESS_DENIED` sem cair em `"default"`.
- **`CT-03` — Exportação e importação de pacote de promoção assinado (CA-02, CA-03, RN-006, RN-031):**
  - **Dado** uma versão publicada no tenant/ambiente origem
  - **Quando** exporto o pacote assinado (`HMAC-SHA256` ou `Ed25519` + `checksumSha256`) e importo no destino com `mode=AS_DRAFT` ou `mode=PROMOTE` e `Idempotency-Key`
  - **Então** `AS_DRAFT` aplica como rascunho (`201`) sem publicar, `PROMOTE` abre `ChangeRequest` (`PROMOTE_BUNDLE`, `202`) quando 4-olhos está ativo ou publica quando dispensado, e registra histórico em `promotion_bundles`.
- **`CT-04` — Rejeição de pacote adulterado ou com dependências ausentes (CA-03, RN-031):**
  - **Dado** um `PromotionBundleManifest` com assinatura inválida, checksum divergente ou conector/modelo ML ausente no tenant destino
  - **Quando** envio `POST /api/v1/promotions/import`
  - **Então** a API rejeita com `422 SIGNATURE_INVALID`, `422 CHECKSUM_MISMATCH` ou `422 MISSING_BUNDLE_DEPENDENCY`.
- **`CT-05` — Sincronização GitOps com validação HMAC e idempotência por `commitSha` (CA-04, CA-05, RN-006, RN-031):**
  - **Dado** uma configuração GitOps ativa referenciando `webhookSecretEnvVarName` (nunca segredo literal)
  - **Quando** chega um webhook `POST /api/v1/gitops/webhooks/{configId}` com assinatura inválida
  - **Então** responde `401 INVALID_WEBHOOK_SIGNATURE`; se a assinatura HMAC-SHA256 em tempo constante for válida, aplica apenas como `DRAFT` (ou `ChangeRequest`), nunca sobrescrevendo `PUBLISHED`, e ignora reentrega do mesmo `commitSha`.
- **`CT-06` — Filtro multi-tenant nos runtimes (CA-01, RN-007, RN-031):**
  - **Dado** um runtime configurado com `TENANT_ID=tenant-a`
  - **Quando** recebe evento Kafka destinado a `tenant-b`
  - **Então** o evento é ignorado e o heartbeat emitido inclui `tenantId: "tenant-a"`.

### 3.2 Matriz de Rastreabilidade
| Caso | CA | RN | Camada de Teste |
| :--- | :---: | :---: | :--- |
| `CT-01` | `CA-01` | `RN-031` | Unitário (`TenantPromotionGitOpsServicesTest`) + IT (`Onda4DecisionIntelligenceMultiTenantIT`) |
| `CT-02` | `CA-01` | `RN-022`, `RN-031` | Unitário (`TenantPromotionGitOpsServicesTest`) |
| `CT-03` | `CA-02`, `CA-03` | `RN-006`, `RN-031` | Unitário (`TenantPromotionCoreTest`, `TenantPromotionGitOpsServicesTest`) + IT + E2E |
| `CT-04` | `CA-03` | `RN-031` | Unitário (`TenantPromotionCoreTest`, `TenantPromotionGitOpsServicesTest`) + IT |
| `CT-05` | `CA-04`, `CA-05` | `RN-006`, `RN-031` | Unitário (`TenantPromotionGitOpsServicesTest`) + IT |
| `CT-06` | `CA-01` | `RN-007`, `RN-031` | Unitário (`RuntimeOnda4Test`, `KieRuntimeOnda4Test`) |

---

## Camada 4 — Registro de Entrega e Sincronização (`escrever-documentacao`)

- **Implementação entregue:**
  - `decision-core`: `com.plataformadecisao.core.tenant` (`TenantId`, `PromotionBundleManifest`, `PromotionBundleCrypto` com `Ed25519`, `HMAC-SHA256`, webhook constant-time e SHA-256 canônico).
  - `control-plane`: pacotes `tenant/` (`TenantContextFilter` *fail-closed* `403`, `DefaultTenantMigrationRunner`, `TenantManagementService`), `promotion/` (`PromotionBundleService`, `PROMOTE_BUNDLE` 4-olhos) e `gitops/` (`GitOpsService` anti-SSRF, HMAC `401`, idempotência `commitSha`). Correção de upgrade validada ao vivo renomeando índices descendentes para `idx_*_tenant_engine_version_desc`.
  - `engine-runtime` & `kie-engine-runtime`: `tenantId` em heartbeats e filtro retrocompatível nos listeners Kafka.
  - Frontend Angular 22.3.0: `core/tenant/` (`TenantContextService`, `tenantInterceptor`), seletor no `LayoutShellComponent` e features lazy `features/tenants/`, `features/promotions/`, `features/gitops/`.
- **Métricas reais verificadas (Onda 4 / `EP-009`):**
  - Pureza hexagonal: `0` violações nos 5 módulos.
  - Maven `verify`: **`511/511`** (`0` falhas, `0` erros, `0` skips).
  - PITest: `decision-core` **`80%`**, `control-plane` **`81%`**, `engine-runtime` **`80%`**, `kie-engine-runtime` **`80%`**, `decision-gateway` **`93%`**.
  - Frontend: Vitest **`86/86` arquivos / `202/202` testes**, `ng build` Initial **`308.04 kB` (`83.86 kB` gzip)**, StrykerJS Onda 4 **`80.69%`** (`core/tenant` **`75.00%`**, `promotions` **`79.49%`**, `tenants` **`86.67%`**, `gitops` **`75.00%`**), Playwright E2E **`19/19`**.
  - Smoke live sobre volume MongoDB real das Ondas 1–3: `control-plane :8080` `HTTP 200 UP` (`/api/v1/tenants` retornou `default`, `/api/v1/engines` preservou motores legados como `analise-fraude-transacao`, `/api/v1/ml-models` e `/api/v1/promotions/history` `HTTP 200 []`) e `decision-gateway :8088` `HTTP 200 UP`. `docker compose down` (sem `-v`) e `ALL_PORTS_FREE`.
- **Sincronização anti-drift:** [ADR-0012](../../contexto/adrs/ADR-0012-multi-tenancy-logico-promocao-assinada-e-gitops.md), contratos REST atualizados e `RN-031` promovida para `ativa`.
