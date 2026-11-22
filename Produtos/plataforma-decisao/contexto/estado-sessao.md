---
tipo: checkpoint-sessao
camada: contexto-projeto
projeto: plataforma-decisao
status: ativo
atualizado_em: 2026-11-22
tags: [sessao, checkpoint, retomada, plataforma-decisao, ep-003, us-009, us-010, us-011]
---

# Estado da Sessão e Checkpoint — Plataforma Interna de Decisão

> **Como retomar na próxima sessão:** abra uma nova conversa limpa e peça ao agente para ler este arquivo (`Produtos/plataforma-decisao/contexto/estado-sessao.md`) antes de continuar o desenvolvimento.

---

## 1. Resumo do Que Já Foi Concluído

### Cofre Global e Organização Multiprojetos
- Cofre de Contexto modular em `vault/`, roteador raiz [AGENTS.md](../../../AGENTS.md), habilidades em `.agents/skills/`, infraestrutura Docker em [docker-compose.yml](../../../infra/local/docker-compose.yml) e isolamento de projetos em [Produtos/README.md](../../../Produtos/README.md).

### Projeto Ativo: `plataforma-decisao` (`Produtos/plataforma-decisao/`)
- **Contexto de Negócio:** [visao-produto.md](./visao-produto.md), [personas.md](./personas.md), [glossario-dominio.md](./glossario-dominio.md), [regras-negocio.md](./regras-negocio.md) (`RN-001` a `RN-014` `ativa`; `RN-015`..`RN-016` `proposta` para `EP-003`).
- **Épicos:** [EP-001](./epicos/EP-001-portal-parametrizacao-regras.md), [EP-002](./epicos/EP-002-runtime-isolado-sincrono-observabilidade.md) e [EP-003](./epicos/EP-003-motor-decisao-apache-kie-dmn.md).
- **ADRs do Projeto:** [ADR-0001](./adrs/ADR-0001-arquitetura-multimodulo-control-execution-plane.md) (Reactor Maven multi-módulo `decision-core`, `control-plane`, `engine-runtime`), [ADR-0002](./adrs/ADR-0002-modelo-regras-outbox-fanout-runtime.md) (`aceita` — modelo polimórfico de regras, Embedded Outbox, fan-out Kafka e topologia reativa) e [ADR-0003](./adrs/ADR-0003-motor-apache-kie-dmn.md) (`aceita` — Apache KIE DMN `kie-dmn-core:10.2.0` embarcado e segregação `RN-013`).
- **Histórias:**
  - `US-001` a `US-011`: **100% concluídas** em [historias/concluidas/](../historias/concluidas/) (`US-001`..`US-011`).
  - `US-012` a `US-015` (`EP-003` — Apache KIE DMN): em `status: backlog` em [historias/backlog/](../historias/backlog/).

### Backend da `US-001` Concluído e Validado (`Produtos/plataforma-decisao/apps/backend/`)
- **Reactor & Wrapper:** `pom.xml` pai (`spring-boot-starter-parent:4.2.0`, Java 25, `springdoc:3.2.1`, `pitest-maven:1.30.2`, `pitest-junit5-plugin:1.2.3`), `mvnw`, `mvnw.cmd`.
- **Módulo `decision-core` (100% Java 25 puro):**
  - Produção (`com.plataformadecisao.core.engine`): `EngineKey`, `FieldType`, `InputFieldDefinition`, `OutputFieldDefinition`, `EngineContract`, `ContractFieldValidation`, `InvalidEngineKeyException`, `InvalidEngineContractException`.
  - Testes (`27` testes passando): `EngineKeyTest` (`16`), `EngineContractTest` (`11`).
  - **PITest `decision-core`:** Line Coverage `68/70 (97%)`, Mutation Score `31/32 (97%)`, `0` mutantes sem cobertura.
- **Módulo `control-plane` (Spring Boot 4.2.0, Arquitetura Hexagonal):**
  - `domain/`, `application/`, `adapter/out/persistence/`, `config/` e `adapter/in/web/` completos — incluindo `EngineController` (`/api/v1/engines`: `POST`, `GET` paginado, `GET /{engineKey}`, `PUT /{engineKey}`), `EngineContractCompatibilityPort` + `IncompatibleContractChangeException` (`RN-011`), `GlobalExceptionHandler` (`ProblemDetail` RFC 9457), `CorrelationIdFilter`, `EngineWebMapper` e DTOs `record`.
  - Testes unitários e `@WebMvcTest` (`77` testes passando): `DecisionEngineTest` (`18`), `ListEnginesQueryTest` (`11`), `EngineManagementServiceTest` (`14`), `MongoEngineRepositoryAdapterTest` (`8`), `EngineControllerTest` (`26`).
  - **PITest `control-plane`:** Line Coverage `134/134 (100%)`, Mutation Score `71/72 (99%)`, `0` mutantes sem cobertura.
  - **Integração Testcontainers (Fase 5 Concluída):** `EngineControlPlaneIT.java` executado e aprovado via `.\mvnw.cmd verify` (`5` testes passando com MongoDB 8 real via Testcontainers, `0` falhas/skips — validando índices MongoDB 8, jornada `CT-01`->`CT-02`->`CT-03`, `CT-06`, `CT-10` e `ProblemDetail`).
  - **Pureza Hexagonal & Empacotamento:** `0` imports proibidos (`org.springframework`, `tools.jackson`, `com.fasterxml`, `jakarta.`) em `decision-core/src/main/java` e `control-plane/.../engine/{domain,application}`; `.\mvnw.cmd package -DskipTests` concluído com `BUILD SUCCESS`.
  - Documentação atualizada em [apps/backend/README.md](../apps/backend/README.md).

### Frontend Angular 22.3.0 da `US-001` Concluído (`Produtos/plataforma-decisao/apps/frontend/`)
- **Workspace & Config:** Angular `22.3.0` (Standalone, Zoneless, `@angular/build`, Vitest `5.x`, TypeScript `strict: true` + `strictTemplates: true`), `proxy.conf.json` (`/api` -> `http://localhost:8080`) e `stryker.config.json`.
- **Núcleo & Compartilhado (`src/app/core/`, `src/app/shared/`):**
  - `ProblemDetail` + `ProblemDetailError` + `normalizeHttpError()` (RFC 9457), `correlationIdInterceptor` (`X-Correlation-Id`), `problemDetailInterceptor`, `LayoutShellComponent` e `ProblemDetailAlertComponent`.
- **Feature `features/engines/`:**
  - `engine.model.ts`, `EnginesApiService`, `EnginesStore` (Signals), `EngineStatusBadgeComponent`, `EngineTableComponent`, `ContractFieldsEditorComponent` (entrada/saída com duplicidade *case-insensitive* e acessibilidade), `EngineListPageComponent`, `EngineDetailPageComponent`, `EngineFormPageComponent` (criação e edição com `engineKey` `readonly` e preservação de formulário em erros) e `engines.routes.ts`.
- **Qualidade & Auditoria Frontend (Fase 5 Concluída):**
  - `npm.cmd test`: `13` arquivos, `40` testes Vitest passando (`0` falhas, `0` skips).
  - `npm.cmd run build`: build de produção concluído sem erros (`3.619 s`).
  - `npm.cmd run test:mutation` (StrykerJS `10.1.1` com `@analogjs/vite-plugin-angular`, `vitest.config.ts` e `tsconfig.json`, sem excluir módulos `core/`, `shared/` ou `features/engines/`): **88,10%** *mutation score* (`444` mortos, `60` sobreviventes, `0` sem cobertura; mínimo exigido: `>= 75%`).
  - `npm.cmd run test:e2e` (Playwright `1.65.1` em Chromium com POM `e2e/pages/engines.page.ts` e mock stateful em `e2e/support/mock-engines-api.ts`, também validado contra backend real com `$env:E2E_LIVE_BACKEND='true'`): `2/2` testes passando (`CT-01 -> CT-02 -> CT-03 -> CT-12` com `page.reload()` e `CT-11` `409 RN-001` preservando inputs), `0` skips.
  - Documentação atualizada em [apps/frontend/README.md](../apps/frontend/README.md), [README.md](../README.md), [CHANGELOG.md](../CHANGELOG.md) e [contratos-rest-control-plane.md](../docs/contratos-rest-control-plane.md).

### Execução Local & Sync do Cofre da `US-001` Concluídos (Fases 6 e 7)
- **Infraestrutura Docker Compose (`infra/local/docker-compose.yml`):** `local-mongodb` (`:27017` `healthy`), `local-kafka` (`:9092` `healthy`), `local-kafka-ui` (`:8085` `UP 200`), `local-mongo-express` (`:8086` `Up`).
- **Serviços da Aplicação:** `control-plane` em `http://localhost:8080/actuator/health` (`UP 200`) e Portal Angular em `http://localhost:4200` (`UP 200`), validados com `healthcheck-local.ps1 -Projeto plataforma-decisao` e Playwright E2E real (`$env:E2E_LIVE_BACKEND='true'`, `2/2` passando).

### Backend da `US-002` (Fase 4A — `T1`, `T2`, `T3`) Concluído e Validado (`Produtos/plataforma-decisao/apps/backend/`)
- **Módulo `decision-core` (`com.plataformadecisao.core.rule` — 100% Java 25 puro):**
  - Produção: `RuleDefinition` (`sealed interface`), `DecisionTableDefinition`, `DecisionRule`, `RuleCondition`, `HitPolicy`, `ConditionOperator`, `RuleContractValidator` (matriz `FieldType x ConditionOperator`, normalização `BigDecimal`, `RN-003`, `RN-004`, `RN-012`) e `InvalidRuleDefinitionException`.
  - Testes (`33` testes passando no módulo): `DecisionTableDefinitionTest`, `RuleContractValidatorTest`, `EngineKeyTest`, `EngineContractTest`.
  - **PITest `decision-core`:** Line Coverage `332/337 (99%)`, Mutation Score `133/140 (95%)`, `0` mutantes sem cobertura.
- **Módulo `control-plane` (`com.plataformadecisao.controlplane.ruleset`):**
  - Produção: `RuleDraft`, `RuleDraftNotFoundException` (`DRAFT_NOT_FOUND`), `RuleDraftConcurrencyException` (`OPTIMISTIC_LOCK_CONFLICT`), `GetRuleDraftUseCase`, `SaveRuleDraftUseCase`, `RuleDraftRepositoryPort`, `RuleDraftManagementService`, `DraftEngineContractCompatibilityAdapter` (`RN-011` `@Primary`), `RuleDraftDocument` (`rule_drafts` com `idx_rule_drafts_engine_key_unique` e `idx_rule_drafts_updated_at_desc`), `SpringDataRuleDraftRepository`, `RuleDraftPersistenceMapper` (`BigDecimal <-> Decimal128`), `MongoRuleDraftRepositoryAdapter`, `RuleDraftController` (`GET`/`PUT /api/v1/engines/{engineKey}/draft`), `RuleDraftWebMapper`, DTOs `record`, `RuleDraftBeanConfig` e extensão do `GlobalExceptionHandler`.
  - Testes unitários e `@WebMvcTest` (`87` testes passando no módulo) + **Testcontainers (`RuleDraftControlPlaneIT` + `EngineControlPlaneIT` com `mongo:8`):** `7` testes de integração passando via `.\mvnw.cmd verify`.
  - **PITest `control-plane`:** Line Coverage `243/243 (100%)`, Mutation Score `99/102 (97%)`, `0` mutantes sem cobertura.
  - **Pureza Hexagonal:** `0` imports proibidos (`org.springframework`, `tools.jackson`, `com.fasterxml`, `jakarta.`) no núcleo e em `{engine,ruleset}/{domain,application}`.

### Frontend Angular 22.3.0, QA (Fase 5) e Validação Local (Fases 6 e 7) da `US-002` Concluídos
- **Feature `features/rules/`:**
  - `models/rule-draft.model.ts`: `HitPolicy` (`'FIRST' | 'PRIORITY'`), `ConditionOperator`, `OPERATORS_BY_FIELD_TYPE`, `allowedOperatorsForType`, `resolveInputFieldType`, `parseTypedValue`, `formatTypedValue`, `RuleConditionDto`, `DecisionRuleDto`, `SaveRuleDraftRequest`, `RuleDraftResponse`.
  - `data/rules-draft-api.service.ts`: `GET` e `PUT /api/v1/engines/{engineKey}/draft`.
  - `data/rule-draft.store.ts`: `RuleDraftStore` baseado em Signals (`draft`, `isEmpty`, `loading`, `saving`, `error`), tratando `404 DRAFT_NOT_FOUND` como estado inicial vazio (`isEmpty() = true`) sem alerta de erro, `startNewDraft()` e `saveDraft()` preservando estado em falhas `ProblemDetail`.
  - `ui/hit-policy-selector/hit-policy-selector.component.ts`: `HitPolicySelectorComponent` (`FIRST` vs `PRIORITY`, `ChangeDetectionStrategy.OnPush`).
  - `pages/decision-table-editor/decision-table-editor.page.{ts,html,scss}`: `DecisionTableEditorPageComponent` (`OnPush`) com reordenação acessível por teclado (Mover para cima/baixo atualizando `order = index`), filtro dinâmico de operadores por `FieldType`, alerta visual `role="alert"` para múltiplos fallbacks (sem condições) e editor de `defaultOutput`.
  - **Rotas & Navegação:** rota lazy `:engineKey/rules` em `engines.routes.ts` e botão `"Tabela de decisão (Rascunho)"` em `engine-detail.page.html`.
- **Qualidade & Validação Local Completa (`T5` e `T6` Concluídos):**
  - `npm.cmd test`: **`18` arquivos de teste / `52` testes Vitest passando** (`0` falhas, `0` skips).
  - `npm.cmd run build`: build de produção concluído sem erros (`decision-table-editor-page` lazy chunk gerado).
  - `npm.cmd run test:mutation` (StrykerJS sem excluir arquivos de `features/rules/`): **84,87%** *mutation score* geral (`729` mortos, `125` sobreviventes, `5` sem cobertura) e **80,28%** na feature `features/rules/` (`rule-draft.store.ts` `97,22%`, `rules-draft-api.service.ts` `100%`, `hit-policy-selector.component.ts` `100%`, `rule-draft.model.ts` `94,00%`, `decision-table-editor.page.ts` `65,36%`).
  - `npm.cmd run test:e2e` (Playwright Chromium): **`4/4` testes passando** nos modos mock (`8.0s`) e **backend real + MongoDB 8** (`$env:E2E_LIVE_BACKEND='true'`, `6.4s`), cobrindo `engines.spec.ts` (`2/2`) e `rules.spec.ts` (`2/2` com estado vazio `404 DRAFT_NOT_FOUND`, filtro de operadores, reordenação, persistência `v0 -> v1` após `page.reload()` e preservação do editor em `422 INVALID_RULE_DEFINITION`).
  - **Execução Local (`rodar-projeto-local`):** `control-plane` atualizado reiniciado em `:8080` (`UP 200`), `healthcheck-local.ps1` validado (MongoDB `:27017` `UP`, Kafka `:9092` `UP`, Kafka UI `:8085` `UP 200`, Angular `:4200` `UP 200`) e documentação/governança sincronizada (`RN-003` e `RN-011` -> `ativa`, `README.md`, `CHANGELOG.md`, `apps/frontend/README.md`, `US-002` movida para `historias/concluidas/`).

### Entrega Completa da `US-003` — Sandbox de Simulação (Fases 4A, 4B, 5, 6 e 7)
- **Backend (`decision-core` & `control-plane`):**
  - `decision-core` (`com.plataformadecisao.core.evaluation` + `NumericValues` em `com.plataformadecisao.core.rule`): `InputPayloadValidator`, `DecisionTableEvaluator`, `RuleEvaluator`, `EvaluationResult`, `RuleEvaluationTrace`, `ConditionEvaluationTrace`, `InvalidEvaluationInputException`, `InputViolation`, `RuleEvaluationStatus` — avaliação determinística `AND` intralinha, campos opcionais ausentes/nulos -> `false`, `FIRST`/`PRIORITY` com desempate por `order`, comparação numérica `BigDecimal.compareTo`, fallback único e saída padrão (`RN-009`).
  - `control-plane` (`com.plataformadecisao.controlplane.sandbox`): `SimulationTarget`, `SimulationCommand`, `PublishedRuleSnapshot`, `SimulationOutcome`, `PublishedSnapshotNotFoundException`, `SimulateRuleUseCase`, `PublishedSnapshotReaderPort`, `SandboxSimulationService` (*read-only*, sem escrita em banco nem Kafka), `NoOpPublishedSnapshotReaderAdapter`, `SandboxBeanConfig`, `SandboxController` (`POST /api/v1/engines/{engineKey}/simulate`), `SandboxWebMapper`, DTOs `record` e handlers em `GlobalExceptionHandler`.
  - **Qualidade Backend (`US-003`):** `145` testes passando (`.\mvnw.cmd verify`: `44` em `decision-core`, `92` unitários/`@WebMvcTest` em `control-plane`, `9` Testcontainers `mongo:8` ITs incluindo `SandboxControlPlaneIT`), PITest **`90%`** em `decision-core` (`217/241`, Line Coverage `545/560 = 97%`) e **`94%`** em `control-plane` (`110/117`, Line Coverage `299/299 = 100%`, `0` sem cobertura), além de `0` imports proibidos na auditoria hexagonal.
- **Frontend Angular 22.3.0 (`features/sandbox/`):**
  - `models/sandbox.model.ts`, `data/sandbox-api.service.ts`, `data/sandbox.store.ts`, `ui/simulation-result-panel/simulation-result-panel.component.ts` e `pages/sandbox/sandbox.page.{ts,html,scss}` na rota lazy `/engines/:engineKey/sandbox` (links em `engine-detail.page.html` e `decision-table-editor.page.html`), com aviso *read-only*, suporte `?target=PUBLISHED&version=N`, abas acessíveis **Formulário Dinâmico** <-> **Editor JSON** sincronizadas, validação imediata de sintaxe JSON e anúncios `aria-live="polite"`.
  - **Qualidade Frontend & Execução Local (`US-003`):** `23` arquivos / `62` testes Vitest passando (`0` falhas), `npm.cmd run build` OK (`sandbox-page` chunk lazy), StrykerJS **`82,99%`** geral (`888` mortos, `167` sobreviventes, `15` sem cobertura; **`75,36%`** em `features/sandbox/`), Playwright E2E **`6/6` passando** em modo mock (`11.2s`) e backend real (`$env:E2E_LIVE_BACKEND='true'`, `10.6s`), `control-plane` ativo em `:8080` (`UP 200`), `RN-004`/`RN-005`/`RN-009`/`RN-012` ativadas em `regras-negocio.md`, docs REST/READMEs/CHANGELOG atualizados e `US-003` movida para `historias/concluidas/`.

### Entrega Completa da `US-004` — Publicação Imutável e Distribuição via Kafka (Fases 4A, 4B, 5, 6 e 7)
- **Backend (`decision-core` & `control-plane`):**
  - `decision-core` (`com.plataformadecisao.core.publication`): `RuleSnapshotChecksum` calculando SHA-256 canônico determinístico sobre `EngineContract` + `DecisionTableDefinition` (`BigDecimal.stripTrailingZeros().toPlainString()`, mapas ordenados via `TreeMap`, switch exaustivo sobre `RuleDefinition` selado).
  - `control-plane` (`com.plataformadecisao.controlplane.publication`): `PublicationDispatchStatus`, `PublicationDispatch`, `RuleSnapshot` (estritamente imutável), `RuleVersionSummary`, `PublishedVersionsPage`, `PublishRuleCommand`, `PublishRuleResult`, `IdempotencyRecord`, `EmptyRuleSetPublicationException` (`RN-006`), `IdempotencyConflictException` (`IDEMPOTENCY_CONFLICT`), `RulePublicationService`, `RulePublicationOutboxRelay` + `PublicationOutboxScheduler` + `PublicationSchedulingConfig`, `RuleSnapshotDocument` (`rule_snapshots` + 3 índices), `IdempotencyKeyDocument` (`idempotency_keys` + TTL 24h), `MongoRuleSnapshotRepositoryAdapter` append-only, `MongoPublishedSnapshotReaderAdapter` (`@Primary` substituindo o no-op do Sandbox `US-003`), `MongoIdempotencyStoreAdapter`, `MongoEngineVersionSequenceAdapter` (`$inc`/`$max` em `engines` e `$set` `basedOnVersion` em `rule_drafts` sem incrementar `@Version`), `RulePublishedEventEnvelope` + `KafkaRulePublishedEventPublisherAdapter` (`KafkaTemplate` + Jackson 3 `JsonMapper`, `acks=all`, `enable.idempotence=true`, partition key `engineKey`, tópico `plataforma-decisao.rules.published.v1`), métricas Micrometer (`plataforma_decisao_publications_total`, gauge `plataforma_decisao_outbox_pending`), `RulePublicationController` (`/publish`, `/versions`, `/versions/latest`, `/versions/{versionNumber}` sem `PUT`/`PATCH`/`DELETE`) e `HttpRequestMethodNotSupportedException` (`405 METHOD_NOT_ALLOWED`) em `GlobalExceptionHandler`.
  - **Qualidade Backend (`US-004`):** `.\mvnw.cmd verify` com **`163/163` testes passando** (`47` em `decision-core`, `105` unitários/`@WebMvcTest` em `control-plane`, `11` Testcontainers ITs com `mongo:8` e `apache/kafka:4.2.2` reais em `EngineControlPlaneIT` `5`, `RulePublicationControlPlaneIT` `2` incluindo pausa real do Kafka para `CT-06` + `Awaitility`, `RuleDraftControlPlaneIT` `2`, `SandboxControlPlaneIT` `2`); PITest **`83%`** em `decision-core` (`228/276`, Line Coverage `648/681 = 95%`) e **`86%`** em `control-plane` (`214/249`, Line Coverage `578/586 = 99%`); auditoria hexagonal com `0` imports proibidos em `81` arquivos.
- **Frontend Angular 22.3.0 (`features/versions/`):**
  - `version.model.ts`, `VersionsApiService` (enviando header `Idempotency-Key`), `VersionsStore` (Signals + `activeVersionNumber = computed(...)` + sincronização de `EnginesStore`), `PublishVersionDialogComponent` (modal acessível `role="dialog"`, focus trap `Tab`/`Shift+Tab`, tecla `Esc`, contador `0/500`, alerta `RN-006` e bloqueio de duplo clique), `VersionHistoryTableComponent` (`Versão ativa`, status Kafka `SENT`/`PENDING`/`FAILED`, UTC e link para Sandbox `?target=PUBLISHED&version=N`), `VersionSnapshotDrawerComponent` (*read-only* com contrato, regras congeladas e checksum) e `VersionsHistoryPageComponent` na rota lazy `/engines/:engineKey/versions` integrada em `engine-detail.page.html` e `decision-table-editor.page.html`.
  - **Qualidade Frontend & Execução Local (`US-004`):** `30` arquivos / **`75/75` testes Vitest passando** (`0` falhas), `npm.cmd run build` OK (`5.442s`), auditoria Angular 22+ com `0` padrões legados em `79` arquivos, **StrykerJS focado em `features/versions/` atingiu `89,72%`** (`249` mortos, `4` timeout, `29` sobreviventes, **`0` sem cobertura**; `version.model.ts` e `version-snapshot-drawer.component.ts` com `100%`), **Playwright E2E `8/8` passando** tanto em mock (`16.4s`) quanto **ao vivo contra Control Plane + MongoDB 8 + Kafka 4.2.2 (`E2E_LIVE_BACKEND=true`, `19.3s`)**, `RN-002` e `RN-006` ativadas em `regras-negocio.md`, e `US-004` movida para `historias/concluidas/`. *(Nota transparente: após o reforço que elevou `features/versions/` para `89,72%`, a reexecução global do StrykerJS sobre `1803` mutantes avançou até `61%` (`862/1803`, `17` sobreviventes) quando foi interrompida por reinício do servidor; opcionalmente pode ser reexecutada com `npm.cmd run test:mutation` para regenerar o relatório HTML global unificado).*

### Entrega Completa da `US-005` — Engine Runtime Isolado & Hot-Reload via Kafka (Fases 4A, 5, 6 e 7)
- **Backend (`engine-runtime` — `apps/backend/engine-runtime/`):**
  - Módulo Maven isolado (Java 25 + Spring Boot 4.2.0 + `decision-core`, **zero MongoDB**):
    - `domain/model`, `domain/exception`, `domain/port/{in,out}`: `RuntimeIdentity` (*fail-fast* em `ENGINE_KEY` inválido/`RN-001` e `INSTANCE_ID` opcional até `120` chars), `ActiveRuleSnapshot`, `IncomingRuleSnapshot`, `RuntimeEvaluationOutcome`, `RuntimeState`, `SnapshotApplyOutcome`, `EngineSnapshotNotLoadedException` (`ENGINE_NOT_READY`), `SnapshotIntegrityException`, `SnapshotActivatedHookPort`.
    - `application/service`: `SnapshotLifecycleService` (filtro `RN-007` por `ENGINE_KEY`, verificação SHA-256 via `RuleSnapshotChecksum`, idempotência por `eventId` + monotonicidade estrita e métricas) e `RuntimeEvaluationService` (`RN-004`, `RN-005`, `RN-008`, `RN-009`, `RN-012` e conformidade LGPD sem logging de `input`/`output`).
    - `adapter/out/memory`: `InMemoryAtomicSnapshotStore` (leitura *lock-free* via `AtomicReference` + cache LRU thread-safe das últimas `1.000` chaves `eventId`).
    - `adapter/support`, `adapter/out/http`, `adapter/in/messaging`: `SnapshotJsonMapper` (`USE_BIG_DECIMAL_FOR_FLOATS`), `ControlPlaneRestClientAdapter` (`RestClient` `/versions/latest`), `RulePublishedKafkaListener` + `KafkaRuntimeConfig` (fan-out `groupId = <prefix>.<ENGINE_KEY>.<INSTANCE_ID>` e `DefaultErrorHandler` com `ObjectProvider<KafkaOperations<?, ?>>` + `DeadLetterPublishingRecoverer` para `-dlt`).
    - `adapter/in/web`, `config`: `EvaluationController` (`POST /api/v1/evaluate` com limite de `65.536` bytes e `GET /api/v1/runtime/info`), `RuntimeExceptionHandler` (`ProblemDetail` `400`/`422`/`503`/`500`), `CorrelationIdFilter`, `RuntimeStartupBootstrap` (`ConsumerStartedEvent` + `ApplicationReadyEvent` + retry em background se Control Plane offline), `RuntimeHealthIndicator` (`UP` pré-publicação) e métricas Micrometer (`plataforma_decisao_active_rule_version`, `plataforma_decisao_evaluations_total`, `plataforma_decisao_evaluation_duration_seconds`).
  - **Empacotamento & Compose:** `engine-runtime/Dockerfile` (multi-stage JDK 25 -> JRE 25 não-root + `curl`) e `Produtos/plataforma-decisao/infra/local/docker-compose.runtimes.yml` (2 instâncias `elegibilidade-credito` `:8081`/`:8082` + 1 instância `alerta-fraude` `:8083`, rede externa `local_dev-local-net`).
- **Qualidade Backend (`US-005`):**
  - Reactor `.\mvnw.cmd verify`: **`197/197` testes passando** (`47` em `decision-core`, `105` unitários/`@WebMvcTest` + `11` ITs no `control-plane`, **`33` unitários/`@WebMvcTest` + `1` `EngineRuntimeIT`** com `KafkaContainer("apache/kafka:4.2.2")` no `engine-runtime`, `0` falhas, `0` skips).
  - PITest nos 3 módulos: `decision-core` **`83%`** (`228/276`, line `95%`), `control-plane` **`86%`** (`214/249`, line `99%`), **`engine-runtime` `96%`** (`44/46`, Line Coverage `152/152 = 100%`, `0` sem cobertura).
  - Auditoria hexagonal e isolamento: `0` imports proibidos em `engine-runtime/{domain,application}` e `0` dependências MongoDB em `engine-runtime`.
- **Validação Local & Sync (`US-005`):** fluxo ponta a ponta validado com `control-plane :8080`, `engine-runtime :8081`, MongoDB 8 e Kafka 4.2.2 (`GET /actuator/health` `UP` -> `503 ENGINE_NOT_READY` -> `publish` no `:8080` -> hot-reload automático `v1` em `:8081` -> `POST /api/v1/evaluate` `200 OK` mesmo após desligar `:8080`, além de `/v3/api-docs`), `RN-007`/`RN-008` ativadas, [contratos-rest-engine-runtime.md](../docs/contratos-rest-engine-runtime.md) criado e `US-005` movida para `historias/concluidas/`.

---

## 2. Onde Paramos e Próximo Passo do Backlog

- **`US-001` a `US-011` 100% Concluídas!** (`historias/concluidas/`). Todos os entregáveis de `EP-001` e `EP-002` estão finalizados, e no **`EP-003`** já entregamos **`US-009`** (`8b70496`), **`US-010`** (`2fd9f1b` na branch `master`) e **`US-011`** (pendente de commit na working tree — Sandbox DMN *read-only* `POST /api/v1/kie-engines/{engineKey}/simulate` com execução DRD via `KieDmnEvaluatorAdapter` sobre `kie-dmn-core:10.2.0`, normalização `BigDecimal`/temporais para Jackson 3, log meta-only LGPD, `NoOpKiePublishedSnapshotReaderAdapter` -> `404 KIE_SNAPSHOT_NOT_FOUND` até `US-012`, página lazy `/kie-engines/:engineKey/sandbox` com alternância Formulário/JSON, nós DRD expansíveis e painel de diagnósticos FEEL; **`290/290`** `.\mvnw.cmd verify`, PITest `control-plane` **`86%` (`406/470`, linha `1072/1082 = 99%`)**, Vitest **`54/54` arquivos / `134/134` testes**, StrykerJS **`78,26%`** nos 5 arquivos `US-011`, bundle inicial **`295.05 kB`**, chunk lazy `kie-dmn-sandbox-page` **`23.69 kB`**, **`8/8` `OnPush`** e Playwright E2E **`13/13`** em mock *stateful*).
- **Auditoria das 15 Histórias (`US-001`..`US-015`) realizada após o commit `2fd9f1b` (pendências documentais/alinhamento identificadas para sanear antes ou durante as próximas entregas):**
  1. **Risco de colisão de `engineKey` na Topologia (`US-014`):** `kie_engines` (`US-009`) não valida unicidade contra `engines`, mas `runtime_instances` (`US-006`) indexa por `_id = engineKey + ":" + instanceId`. Antes de refinar a `US-014`, decidir entre chave composta `(engineType, engineKey)` na topologia ou unicidade global de `engineKey` entre `NATIVE` e `APACHE_KIE_DMN`.
  2. **Links quebrados:** [README.md](../README.md) aponta para `./historias/backlog/US-014-heartbeat-topologia-motores-kie-dmn.md`, mas o arquivo existente é [US-014-heartbeat-topologia-instancias-portal.md](../historias/backlog/US-014-heartbeat-topologia-instancias-portal.md); [ADR-0001](./adrs/ADR-0001-arquitetura-multimodulo-control-execution-plane.md) e [ADR-0002](./adrs/ADR-0002-modelo-regras-outbox-fanout-runtime.md) referenciam caminhos antigos (`em-desenvolvimento/`, `refinadas/`, `backlog/`) de `US-001`, `US-006` e `US-007` já movidas para `historias/concluidas/`.
  3. **`ADR-0003` ausente no frontmatter do backlog `EP-003`:** `US-011`..`US-015` listam `adrs: [ADR-0001, ADR-0002]`, omitindo `ADR-0003`.
  4. **Rótulos `*(proposta)*` defasados em `US-011`..`US-015`:** `RN-013` (`US-009`) e `RN-014` (`US-010`) já são `ativa` em `regras-negocio.md`, mas ainda constam como `proposta`/`propostas` na seção `1.3` de `US-011`..`US-015`.
  5. **Rastreabilidade & Épicos:** coluna `Histórias Vinculadas` em [regras-negocio.md](./regras-negocio.md) desatualizada frente ao frontmatter das histórias; omissões pontuais de `RN-006` no frontmatter de `US-011` e `RN-001` no de `US-013`; e [EP-001](./epicos/EP-001-portal-parametrizacao-regras.md)/[EP-002](./epicos/EP-002-runtime-isolado-sincrono-observabilidade.md) com `status: ativo` apesar de 100% concluídos.
- **Épico em Andamento `EP-003` — Apache KIE DMN (`contexto/epicos/EP-003-motor-decisao-apache-kie-dmn.md`):**
  - Regras `RN-013` e `RN-014` (`ativa`), `RN-015`..`RN-016` (`proposta`) em [regras-negocio.md](./regras-negocio.md), ADR [ADR-0003](./adrs/ADR-0003-motor-apache-kie-dmn.md) e termos no [glossario-dominio.md](./glossario-dominio.md).
  - **Concluídas:**
    - [US-009](../historias/concluidas/US-009-cadastro-motores-kie-dmn-area-portal.md) (Área exclusiva DMN no Portal e cadastro segregado `APACHE_KIE_DMN`)
    - [US-010](../historias/concluidas/US-010-editor-visual-dmn-rascunho-portal.md) (Editor visual DMN *lazy-loaded* no Portal e rascunhos seguros `.dmn`)
    - [US-011](../historias/concluidas/US-011-sandbox-dmn-simulacao-portal.md) (Sandbox DMN *read-only* no Portal com execução de DRD e diagnósticos FEEL)
  - **Restante no Backlog (`US-012` a `US-015` em `historias/backlog/`):**
    - `US-012`: Publicação imutável de snapshots `.dmn`, Embedded Outbox e tópico Kafka dedicado
    - `US-013`: Novo microsserviço isolado `kie-engine-runtime` (`kie-dmn-core`, Zero MongoDB, pré-compilação em *hot-reload*, REST síncrono)
    - `US-014`: Heartbeat `APACHE_KIE_DMN` e painel de topologia DMN no Portal + Compose multi-instância
    - `US-015`: Coleção `.dmn` (`DRD` + `Scorecard COLLECT SUM`), Insomnia e suíte E2E comparativa com evidências
- **Estado do Ambiente Local:** parado com segurança (`docker desktop stop` executado após o `.\mvnw.cmd verify` e zero tarefas em segundo plano); a working tree contém os entregáveis da `US-011` + docs de DoD atualizados (sem `git commit`/`git push`).

---

## 3. Pontos de Atenção do Ambiente Local

- **JDK 25:** instalado em `C:\Program Files\Java\jdk-25`, porém `JAVA_HOME` global aponta para JDK 21. Sempre exportar `$env:JAVA_HOME = 'C:\Program Files\Java\jdk-25'; $env:Path = "$env:JAVA_HOME\bin;$env:Path"` antes de rodar `./mvnw.cmd`.
- **Node/npm:** atualizado para **Node `v22.23.5`** / `npm 10.9.9` (`C:\Program Files\nodejs\`). No PowerShell, execute `npm.cmd` / `npx.cmd` pois `npm.ps1` é bloqueado pela ExecutionPolicy local.
- **Playwright Chromium:** browser instalado localmente (`playwright install chromium`).
- **Docker:** **Docker Desktop (`29.9.3`, `OSType=linux`)** com containers compartilhados `local-mongodb` (`:27017`), `local-kafka` (`:9092`), `local-kafka-ui` (`:8085`) e `local-mongo-express` (`:8086`) em `infra/local/docker-compose.yml`, e compose multi-instância dos runtimes em `Produtos/plataforma-decisao/infra/local/docker-compose.runtimes.yml`. Em execução pelo terminal automatizado, inicie e encerre o Docker Desktop na mesma sessão (`docker desktop start` ... `docker desktop stop`).

---

## 4. Próximo Passo Recomendado na Nova Sessão

> **Opção A — Corrigir primeiro as pendências documentais/topologia listadas na seção 2 e depois seguir para a `US-012`:**
> *"Leia `Produtos/plataforma-decisao/contexto/estado-sessao.md`, aplique as correções pendentes da seção 2 e em seguida refine e execute a `US-012` (`Produtos/plataforma-decisao/historias/backlog/US-012-publicacao-imutavel-dmn-outbox-kafka.md`)."*
>
> **Opção B — Seguir direto para a `US-012` (Publicação imutável DMN, Embedded Outbox e Kafka):**
> *"Leia `Produtos/plataforma-decisao/contexto/estado-sessao.md` e `Produtos/plataforma-decisao/historias/backlog/US-012-publicacao-imutavel-dmn-outbox-kafka.md` para refinar tecnicamente e executar a US-012."*
