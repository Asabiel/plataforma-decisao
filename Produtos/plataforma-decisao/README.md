# Plataforma Interna de Decisão (`Produtos/plataforma-decisao/`)

Plataforma distribuída de motores de regras isolados (Execution Plane em containers independentes e configuráveis por `ENGINE_KEY`) geridos por um **Portal Único de Parametrização** (Control Plane).

---

O [guia de navegação do Portal](./docs/portal.md) descreve o painel inicial, a investigação de incidentes, os catálogos e a consulta de evidências locais.

## Visão Geral e Configuração de Isolamento

- **Slug do Projeto:** `plataforma-decisao`
- **Banco MongoDB (na infra compartilhada):** `plataforma_decisao_db` (exclusivo do `control-plane`, incluindo **GridFS** para artefatos ML `<= 50 MB`)
- **Multi-Tenancy Lógico (`ADR-0012`):** segregação por `tenantId` via cabeçalho `X-Tenant-Id` (tenant padrão retrocompatível: `default`)
- **Prefixo de Tópicos Kafka:** `plataforma-decisao.<entidade>.<evento>.v1`
- **Portas Locais Previstas:**
  - Portal / Control Plane Backend (`control-plane`): `8080`
  - Gateway Central Stateless (`decision-gateway`): `8088`
  - Portal Frontend Angular (`apps/frontend`): `4200`
  - Instâncias de Motor Isolado Nativo (`engine-runtime`): `8081`, `8082`, `8083`, ... (parametrizáveis por container via [docker-compose.runtimes.yml](./infra/local/docker-compose.runtimes.yml))
  - Instâncias de Motor Apache KIE DMN (`kie-engine-runtime`): `8091`, `8092`, `8093` via [docker-compose.kie-runtimes.yml](./infra/local/docker-compose.kie-runtimes.yml) (`8081` padrão local em processo)
  - Infraestrutura Local Compartilhada ([docker-compose.yml](../../infra/local/docker-compose.yml)): MongoDB 8 (`27017`), Apache Kafka 4.2.2 KRaft (`9092`), Kafbat Kafka UI (`8085`) e Mongo Express (`8086`)

---

## Arquitetura Conceitual

A arquitetura adota separação estrita entre **Control Plane** (parametrização, governança, persistência e observabilidade), **Gateway Central Stateless** (roteamento resiliente opcional) e **Execution Plane** (runtimes isolados por `ENGINE_KEY`, sem banco de dados e com autonomia *offline*), consolidando as decisões de [`ADR-0001`](./contexto/adrs/ADR-0001-arquitetura-multimodulo-control-execution-plane.md) a [`ADR-0012`](./contexto/adrs/ADR-0012-multi-tenancy-logico-promocao-assinada-e-gitops.md) (`EP-001` a `EP-011`).

### 1. Visão de Containers (Control Plane, Gateway & Execution Plane)

```mermaid
flowchart LR
    Users["Analistas, Aprovadores & SREs"] --> UI["Portal Único por Tarefa<br/>(Angular 22.3 · :4200)"]
    UI -->|"REST + X-Tenant-Id (:8080)"| CP["Control Plane API<br/>(Spring Boot 4.2 + Java 25 · :8080)"]
    CP -->|"MongoDB + GridFS"| DB[("MongoDB 8<br/>(plataforma_decisao_db · :27017)")]
    CP <-->|"Embedded Outbox / Consumers"| K["Apache Kafka 4.2.2 KRaft<br/>(:9092)"]
    Clients["Sistemas Consumidores"] -->|"POST /api/v1/gateway/evaluate/{type}/{key}"| GW["Decision Gateway Stateless<br/>(Circuit Breaker & Rate Limit · :8088)"]
    Clients -->|"REST Direto (:8081+ / :8091+)"| EN["Execution Plane Nativo<br/>(engine-runtime · Zero MongoDB)"]
    Clients -->|"REST Direto (:8081+ / :8091+)"| EK["Execution Plane DMN<br/>(kie-engine-runtime · Zero MongoDB)"]
    Clients <-->|"Async (decisions.input.v1 / evaluated.v1)"| K
    GW -->|"Proxy HTTP Resiliente"| EN
    GW -->|"Proxy HTTP Resiliente"| EK
    K <-->|"Fan-out Snapshots/Policies/Connectors/ML<br/>+ Heartbeat, Auditoria LGPD & Shadow"| EN
    K <-->|"Fan-out Snapshots/Policies/Connectors/ML<br/>+ Heartbeat, Auditoria LGPD & Shadow"| EK
    EN -->|"HTTPS Anti-SSRF (Cache + Fallback)"| Ext["APIs Externas de Enriquecimento"]
    EK -->|"HTTPS Anti-SSRF (Cache + Fallback)"| Ext
```

### 2. Módulos e Componentes da Plataforma

| Módulo | Localização / Porta | Papel Arquitetural e Isolamento |
| :--- | :--- | :--- |
| **`decision-core`** | `apps/backend/decision-core` *(biblioteca pura)* | Java 25 puro (`0` imports Spring, Mongo, Kafka, KIE ou Jackson). Concentra `EngineKey`, `RuleDefinition` selada (`DecisionTableDefinition`), `DecisionTableEvaluator` (`BigDecimal`), `RuleSnapshotChecksum`/`DmnSnapshotChecksum` (SHA-256 canônico), `SlidingWindowCounter` (`60s` *lock-free*), análise estática de qualidade (`gaps`, `overlaps`, redundâncias), `DeterministicTrafficSplitter`, `PiiMasker` (LGPD), `SsrfUrlValidator`, `SimpleCircuitBreaker`/`SimpleRateLimiter`, validadores/avaliadores *pure-Java* `PMML`/`ONNX`, `CounterfactualSolver` (`<= 1.000` iterações), `TenantId` e `PromotionBundleCrypto` (`Ed25519`/`HMAC-SHA256`). |
| **`control-plane`** | `apps/backend/control-plane` (`:8080`) | Spring Boot 4.2.0 hexagonal e único dono do `MongoDB 8` (`plataforma_decisao_db` + `GridFS`). Provê multi-tenancy lógico (`X-Tenant-Id`), domínios segregados `NATIVE` (`/api/v1/engines`) e `APACHE_KIE_DMN` (`/api/v1/kie-engines` com `org.kie:kie-dmn-core:10.2.0` puro e parser anti-XXE/`512 KB`), Sandbox *read-only* e contrafactual, análise estática, suíte de regressão (gate de publicação), backtesting *What-If*, OIDC/JWT + RBAC + aprovação 4-olhos (`ChangeRequest`), Outbox Relays com *claim lease* atômico (`30s`), ingestão de topologia, auditoria LGPD, *Decision Analytics*/detecção de *drift*, *Model Registry* ML, conectores, assistente de autoria por IA (somente `DRAFT`), promoções assinadas (`DEV → HML → PRD`) e webhooks GitOps. |
| **`engine-runtime`** | `apps/backend/engine-runtime` (`:8081+`) | Runtime isolado (Spring Boot 4.2.0, **Zero MongoDB**) parametrizado por `ENGINE_KEY` para tabelas de decisão nativas (`NATIVE`). Mantém snapshot *lock-free* em memória (`AtomicReference`), slot dual-version para experimentos (`SHADOW` e `SPLIT`), enriquecimento pré-avaliação, inferência `ONNX`, avaliação assíncrona opcional via Kafka e autonomia *offline* total (`RN-008`). |
| **`kie-engine-runtime`** | `apps/backend/kie-engine-runtime` (`:8081+` / `:8091..:8093`) | Runtime isolado (Spring Boot 4.2.0 + `kie-dmn-core:10.2.0`, **Zero MongoDB**) parametrizado por `ENGINE_KEY` para modelos OMG DMN 1.3–1.5 (`DRD`, `FEEL`, *Scorecards* `COLLECT SUM`). Executa pré-compilação fora do caminho crítico no bootstrap/*hot-reload* (`RN-015`), slot dual-version, enriquecimento e inferência `PMML` + `ONNX`. |
| **`decision-gateway`** | `apps/backend/decision-gateway` (`:8088`) | Gateway HTTP central *stateless* opcional (Spring Boot 4.2.0, **Zero MongoDB / Zero Kafka / Zero KIE**). Expõe `POST /api/v1/gateway/evaluate/{engineType}/{engineKey}` com resolução estática ou DNS Kubernetes (`<engineKey>-runtime:8081` e `<engineKey>-kie-runtime:8081`), *circuit breaker*, *rate limiter* por motor e propagação de `X-Correlation-Id` / `X-Gateway-Target-Engine`. |
| **Portal Único** | `apps/frontend` (`:4200`) | Angular 22.3.0 (Standalone, Zoneless, Signals, `OnPush`, locale `pt-BR`). Organizado por tarefa a partir de `/overview` com seletor global de tenant e 13 destinos em 4 áreas: **Operação** (*Visão geral*, *Topologia*, *Continuidade*), **Autoria** (*Motores*, *Motores DMN (KIE)* com editor visual `@kie-tools/dmn-editor-standalone` *lazy* em `iframe`, *Conectores*, *Modelos ML*), **Governança** (*Aprovações*, *Promoções*, *Auditoria & Decision Trace*, *Evidências* locais Kind) e **Administração** (*Tenants*, *GitOps*). |

### 3. Pipeline de Execução Híbrida no Execution Plane

Nos runtimes (`engine-runtime` e `kie-engine-runtime`), cada decisão executa integralmente em memória seguindo ordem determinística, sem consultar o Control Plane ou o banco de dados:

```mermaid
flowchart LR
    In["Requisição de Decisão<br/>(REST Direto, Gateway :8088 ou Kafka input.v1)"] --> Enrich["1. Enriquecimento HTTP<br/>(Anti-SSRF, Skip-if-Present, Cache & Fallback)"]
    Enrich --> ML["2. Inferência ML em Memória<br/>(ONNX em Nativo/DMN · PMML em DMN)"]
    ML --> Exp["3. Roteamento de Experimento<br/>(Champion/Challenger SPLIT ou Disparo SHADOW)"]
    Exp --> Eval["4. Avaliação Determinística Lock-Free<br/>(Tabela BigDecimal ou DMN Pré-Compilado)"]
    Eval --> Out["Resposta / Evento evaluated.v1<br/>(decisionId, variant, output, appliedModels)"]
    Eval -.-> Side["Filas Assíncronas Não-Bloqueantes<br/>(Mascaramento PII LGPD → audit.v1 & shadow.v1)"]
```

### 4. Barramento de Eventos Kafka (KRaft) e Persistência MongoDB 8

- **Distribuição Control Plane → Runtimes (*Embedded Outbox* com *claim lease* de `30s` → *Fan-out* por instância via `group.id` exclusivo):**
  - `plataforma-decisao.rules.published.v1` (+ `-dlt`) e `plataforma-decisao.kie.rules.published.v1` (+ `-dlt`) — snapshots imutáveis assinados por SHA-256 com CAS monotônico em memória.
  - `plataforma-decisao.experiments.policy.v1` (+ `-dlt`) — ativação/encerramento de experimentos `SHADOW` e `SPLIT` (buscando versões faltantes sob demanda antes da troca atômica do slot).
  - `plataforma-decisao.connectors.updated.v1` e `plataforma-decisao.ml.models.published.v1` — atualização de conectores e metadados leves de modelos ML (binários baixados via HTTP do GridFS com validação SHA-256).
- **Telemetria, Auditoria e Experimentação Runtimes → Control Plane (filas limitadas não-bloqueantes em memória, preservando `RN-008`):**
  - `plataforma-decisao.runtime.heartbeat.v1` (+ `-dlt`) — conectividade (`ONLINE`/`OFFLINE` `30s`), sincronia de versão, `executionsLastMinute`, `tenantId`, `nodeName`/`podNamespace` e remoção condicional monotônica em `lifecycleState=SHUTDOWN`.
  - `plataforma-decisao.decisions.audit.v1` (+ `-dlt`) — registros com PII mascarado na origem (`REDACT` ou `SHA256_HASH`), consumidos por *consumer groups* independentes para **Trilha de Auditoria / Decision Trace** (`decision_audit_logs` com TTL por motor e insumo para *Backtesting*) e **Decision Analytics** (*hit-rate*, regras mortas e alertas de *drift*).
  - `plataforma-decisao.experiments.shadow.v1` — comparações assíncronas `Champion` vs `Challenger` (`shadow_comparisons`, TTL `30d`).
- **Avaliação Assíncrona Consumidores ↔ Runtimes (*Competing Consumers* `plataforma-decisao.async-eval.<engineType>.<engineKey>`):**
  - `plataforma-decisao.decisions.input.v1` → `plataforma-decisao.decisions.evaluated.v1` (com concorrência configurável `app.async-evaluation.concurrency`, deduplicação `eventId` em cache TTL e *allowlist* de `replyTopic`).
- **Persistência MongoDB 8 (`plataforma_decisao_db`):** exclusiva do `control-plane`, com índices compostos prefixados por `tenantId` (`DefaultTenantMigrationRunner`), coleções segregadas para motores nativos (`engines`, `rule_drafts`, `rule_snapshots`, `idempotency_keys`) e DMN (`kie_engines`, `kie_drafts`, `kie_snapshots`, `kie_idempotency_keys`), armazenamento binário em **GridFS** (`<= 50 MB`) e expiração automática via índices **TTL** (`24h` para idempotência e `runtime_instances`, retenção configurável por motor em `decision_audit_logs`, `30d` em `shadow_comparisons` e backtests, `90d` em execuções de regressão e `180d` em `ai_authoring_audit`).

### 5. Governança, Segurança e Operação Kubernetes Multi-Nó

- **Zero-Drift e Autonomia Offline (`ADR-0001`, `ADR-0003`, `RN-008`):** Sandbox e runtimes executam o mesmo avaliador (`decision-core` / `kie-dmn-core:10.2.0`); após o bootstrap inicial, quedas no Control Plane, MongoDB ou Kafka não interrompem `POST /api/v1/evaluate`.
- **Segurança em Profundidade e LGPD (`ADR-0005`, `ADR-0007`, `ADR-0009`, `ADR-0011`, `ADR-0012`):** Resource Server OIDC/JWT (`Spring Security 7.2`) com RBAC (`VIEWER`, `AUTHOR`, `APPROVER`, `OPERATOR`, `ADMIN`), *fail-fast* em produção (`ProdSecurityGuard`) e aprovação 4-olhos (*Maker-Checker* sem autoaprovação); validação *fail-closed* de `X-Tenant-Id` contra claims JWT; defesa anti-XXE e tetos de payload (`64 KB` em avaliação, `512 KB` em XML DMN, `50 MB` em ML); proteção anti-SSRF pós-DNS com `Redirect.NEVER` e segredos referenciados apenas por nome de variável de ambiente; sanitização PII e validação determinística obrigatória no assistente de IA (restrito a `DRAFT`, zero LLM nos runtimes).
- **Prontidão Kubernetes Multi-Nó e Modelo Portal-First (`ADR-0004`, `RN-018`):** containers multi-stage JRE 25 não-root (`UID/GID 10001`, `readOnlyRootFilesystem: true`, flags JVM *container-aware*), probes `liveness` e `readiness` desacopladas (`snapshotReadiness`), `preStop` + *graceful shutdown* (`30s` / `terminationGracePeriodSeconds: 45`), manifestos Kustomize em [infra/k8s/](./infra/k8s/README.md) (`base` + `overlays/{dev,prod}` com HPA, PDB, `topologySpreadConstraints`, `podAntiAffinity` e `ServiceMonitor` Prometheus) e repositórios satélites GitOps oficiais ([Asabiel/motor-exemplo](https://github.com/Asabiel/motor-exemplo) e [Asabiel/motor-exemplo-dm](https://github.com/Asabiel/motor-exemplo-dm)).

---

## Funcionalidades da Plataforma

Catálogo consolidado de todas as funcionalidades implementadas no sistema (`EP-001` a `EP-011`, `US-001` a `US-035`, `RN-001` a `RN-031`).

| Domínio Funcional | Onde Acessar (Portal / Serviço) | Rastreabilidade |
| :--- | :--- | :--- |
| **[Motores Nativos (Tabelas de Decisão)](./docs/funcionalidades/01-motores-nativos-tabelas-decisao.md)** | `/engines`, `control-plane`, `engine-runtime` | `US-001`..`US-005`, `US-018` (`RN-001`..`RN-006`, `RN-009`, `RN-011`, `RN-012`, `RN-019`) |
| **[Motores Padrão OMG DMN (Apache KIE)](./docs/funcionalidades/02-motores-padrao-omg-dmn-apache-kie.md)** | `/kie-engines`, `control-plane`, `kie-engine-runtime` | `US-009`..`US-015` (`RN-013`..`RN-016`) |
| **[Simulação, Qualidade Preventiva & IA](./docs/funcionalidades/03-simulacao-qualidade-preventiva-e-ia.md)** | Sandbox, Regressão, Backtesting, IA & Contrafactual | `US-003`, `US-011`, `US-019`, `US-020`, `US-023`, `US-029` (`RN-020`, `RN-021`, `RN-024`, `RN-030`) |
| **[Execução Distribuída, Gateway & Streaming](./docs/funcionalidades/04-execucao-distribuida-gateway-e-streaming.md)** | `engine-runtime`, `kie-engine-runtime`, `decision-gateway` (`:8088`), Kafka | `US-005`, `US-013`, `US-025`, `US-031` (`RN-007`, `RN-008`, `RN-026`) |
| **[Decision Intelligence Híbrida & Experimentação](./docs/funcionalidades/05-decision-intelligence-hibrida-e-experimentacao.md)** | `/connectors`, `/ml-models`, Experimentos (`SHADOW`/`SPLIT`) | `US-022`, `US-027`, `US-028` (`RN-023`, `RN-028`, `RN-029`) |
| **[Auditoria LGPD, Trace & Decision Analytics](./docs/funcionalidades/06-auditoria-lgpd-trace-e-decision-analytics.md)** | `/audit`, Painel de Analytics & Drift | `US-024`, `US-026` (`RN-025`, `RN-027`) |
| **[Governança, Multi-Tenancy, Promoção & GitOps](./docs/funcionalidades/07-governanca-multitenancy-promocao-e-gitops.md)** | `/approvals`, `/tenants`, `/promotions`, `/gitops` | `US-021`, `US-030` (`RN-022`, `RN-031`) |
| **[Operação em Tempo Real, Continuidade & K8s](./docs/funcionalidades/08-operacao-observabilidade-e-continuidade-k8s.md)** | `/overview`, `/topology`, `/continuity`, `/evidence`, `infra/k8s/` | `US-006`, `US-014`, `US-016`, `US-017`, `US-032`..`US-035` (`RN-010`, `RN-017`, `RN-018`) |

> Cada capacidade possui uma página dedicada com fluxo arquitetural, regras detalhadas, contratos REST/Kafka/MongoDB, limites e códigos de erro em [`docs/funcionalidades/`](./docs/funcionalidades/01-motores-nativos-tabelas-decisao.md). Para consulta e backlog de testes das variações de cada funcionalidade, veja o [Catálogo e Backlog de Cenários de Variação (`VAR-01.1`..`VAR-08.4`)](./docs/catalogo-cenarios-variacao-funcionalidades.md) e as [Demos Executáveis de Conferência de Variações (`demos-variacoes/`)](./demos-variacoes/README.md).

### 1. Motores Nativos de Tabelas de Decisão (`NATIVE`) — [documentação detalhada](./docs/funcionalidades/01-motores-nativos-tabelas-decisao.md)

- **Catálogo e Contratos Tipados (`/engines`):** cadastro de motores (`kebab-case`) com esquema de entrada/saída (`STRING`, `NUMBER` com precisão exata `BigDecimal`/`Decimal128`, `BOOLEAN`, `LIST` e flag `pii`) e bloqueio automático contra quebra de rascunho ativo (`409 RN-011`).
- **Editor de Tabelas de Decisão (`/engines/:engineKey/rules`):** autoria em rascunho (`DRAFT`) com condições `AND` intralinha, operadores filtrados por tipo de dado, *Hit Policies* `FIRST` e `PRIORITY` (desempate determinístico por `order`), ativação/desativação por linha, regra *fallback* única, `defaultOutput` quando não há *match* (`RN-009`) e controle otimista de concorrência (`@Version`).
- **Versionamento Imutável, Diff Visual e Rollback em 1 Clique (`/engines/:engineKey/versions`):** publicação sequencial (`v1, v2, ...`) com assinatura SHA-256 canônica, `Idempotency-Key` (TTL `24h`), distribuição via *Embedded Outbox* + Kafka, comparação estrutural entre versões e *rollback* seguro gerando nova versão sequencial `vN+1` (`rollbackOfVersion = vK`).

### 2. Motores Padrão OMG DMN com Apache KIE (`APACHE_KIE_DMN`) — [documentação detalhada](./docs/funcionalidades/02-motores-padrao-omg-dmn-apache-kie.md)

- **Domínio e Área Exclusiva (`/kie-engines`):** gestão completamente segregada de motores DMN 1.3–1.5 sobre `org.kie:kie-dmn-core:10.2.0` puro embarcado, com coleções, APIs e tópicos independentes dos motores nativos (`RN-013`).
- **Editor Visual DMN Sob Demanda (`/kie-engines/:engineKey/editor`):** editor gráfico `@kie-tools/dmn-editor-standalone` carregado via *lazy-loading* em `iframe` isolado, alternância sincronizada entre diagrama e código XML `.dmn`, importação/exportação de arquivos, inspeção *read-only* de versões publicadas, defesa anti-XXE e limite de `512 KB` (`RN-014`).
- **DRDs Multi-Nó, Expressões FEEL e Scorecards:** avaliação de grafos de decisão compostos (*Decision Requirements Diagrams*), expressões FEEL nativas e tabelas de agregação (`COLLECT SUM`), com pré-compilação fora do caminho crítico no `kie-engine-runtime` (`RN-015`).

### 3. Simulação, Qualidade Preventiva e Inteligência de Autoria — [documentação detalhada](./docs/funcionalidades/03-simulacao-qualidade-preventiva-e-ia.md)

- **Sandbox Read-Only Nativo e DMN (`.../sandbox`):** simulação *stateless* contra `DRAFT` ou qualquer versão `PUBLISHED`, com formulário dinâmico sincronizado ao editor JSON, rastro completo das condições/nós DRD avaliados, diagnósticos FEEL e latência de avaliação.
- **Análise Contrafactual Determinística (*"E se?"*):** *solver* matemático `CounterfactualSolver` (`<= 1.000` iterações, 100% determinístico e sem LLM) integrado ao Sandbox para encontrar a alteração mínima em 1 ou 2 campos de entrada capaz de inverter ou atingir a decisão desejada.
- **Assistente de Autoria por IA (Somente `DRAFT`):** geração opcional de rascunhos de tabelas/DMN e cenários de teste a partir de linguagem natural, protegida por sanitização prévia de PII (`PromptPiiSanitizer`), *rate limit* por ator/tenant, auditoria dedicada (`ai_authoring_audit`) e validação determinística obrigatória antes de exibir sugestões (zero IA nos runtimes).
- **Análise Estática de Qualidade de Regras:** verificação determinística de lacunas (*gaps*), sobreposições (*overlaps*), regras inalcançáveis e condições redundantes (`ERROR` / `WARNING`), configurável como *gate* bloqueante de publicação (`blockOnErrors`).
- **Suíte de Testes de Regressão como Gate:** gestão e importação de casos de teste (`JSON`, `CSV` e `.scesim` para DMN); quando `regressionGateEnabled = true`, bloqueia a publicação caso `100%` dos cenários não passem sobre o exato `draftVersion`/checksum atual.
- **Backtesting e Simulação em Lote (*What-If*):** jobs assíncronos *read-only* comparando versão candidata vs. versão publicada sobre lotes de até `50.000` linhas (`CSV`/`JSONL` até `20 MB` ou amostras reais mascaradas `AUDIT_SAMPLE`), gerando matriz de impacto e migração de decisões.

### 4. Execução Distribuída, Gateway Central e Streaming Assíncrono — [documentação detalhada](./docs/funcionalidades/04-execucao-distribuida-gateway-e-streaming.md)

- **Avaliação REST Síncrona Lock-Free e Autonomia Offline:** `POST /api/v1/evaluate` (`<= 64 KB`) em containers isolados por `ENGINE_KEY` (`engine-runtime` e `kie-engine-runtime`), com leitura em memória via `AtomicReference`, zero dependência de MongoDB, *hot-reload* atômico via *fan-out* Kafka e continuidade total mesmo se Control Plane, MongoDB ou Kafka ficarem indisponíveis (`RN-008`).
- **Decision Gateway Central Stateless (`:8088`):** roteador HTTP opcional (`POST /api/v1/gateway/evaluate/{engineType}/{engineKey}`) com descoberta por mapa estático ou DNS Kubernetes (`<engineKey>-runtime:8081` / `<engineKey>-kie-runtime:8081`), *circuit breaker* e *rate limiter* isolados por motor e propagação de `X-Correlation-Id` / `X-Gateway-Target-Engine`.
- **Avaliação Assíncrona via Kafka:** processamento em *competing consumers* (`decisions.input.v1` → `decisions.evaluated.v1`) com concorrência configurável (`app.async-evaluation.concurrency`), deduplicação por `eventId` em cache TTL e *allowlist* de tópicos de resposta.

### 5. Decision Intelligence Híbrida (Conectores, ML e Experimentação) — [documentação detalhada](./docs/funcionalidades/05-decision-intelligence-hibrida-e-experimentacao.md)

- **Conectores Gerenciados de Enriquecimento (`/connectors`):** integração HTTPS pré-avaliação com validação anti-SSRF pós-resolução DNS (`Redirect.NEVER`), credenciais referenciadas apenas por variável de ambiente (`secretEnvVarName`), otimização *skip-if-present*, cache LRU/TTL (`10.000` entradas), *circuit breaker* por conector e fallback explícito (`FAIL_OPEN_DEFAULT` ou `FAIL_CLOSED`).
- **Model Registry e Inferência ML Pure-Java (`/ml-models`):** upload e versionamento imutável de modelos preditivos `ONNX` (nativo e DMN) e `PMML` 4.x (DMN) até `50 MB` em MongoDB GridFS com verificação SHA-256, pré-carregamento em memória fora do caminho síncrono, políticas `failClosed`/`failOpen` e rastreamento em `appliedModels[]`.
- **Experimentação Segura em Produção (Shadow Mode & Champion/Challenger):** execução simultânea dual-snapshot em memória com até `1` experimento ativo por motor — modo `SHADOW` (avaliação paralela assíncrona sem afetar a resposta `Champion`, persistindo divergências) e modo `SPLIT` (divisão determinística `1%..99%` por hash SHA-256 de `routingKey`), com promoção auditável para `vN+1`.

### 6. Auditoria LGPD, Explicabilidade Individual e Decision Analytics — [documentação detalhada](./docs/funcionalidades/06-auditoria-lgpd-trace-e-decision-analytics.md)

- **Trilha de Auditoria LGPD e Decision Trace Visual (`/audit`):** emissão assíncrona não-bloqueante de cada decisão produtiva com mascaramento de PII na origem (`REDACT` `"***"` ou `SHA256_HASH` com salt antes de publicar no Kafka), expiração TTL configurável por motor e inspeção visual passo a passo por `decisionId` ou `correlationId`.
- **Decision Analytics e Detecção de Drift:** agregação em *consumer group* próprio sobre `decisions.audit.v1` para apurar *hit-rate* por regra/decisão, distribuição de saídas por versão, listagem de **regras mortas** (`0` disparos na janela, padrão `30` dias) e alertas automáticos de *decision drift* condicionados a volume mínimo de amostras (`minSamples`).

### 7. Governança Corporativa, Multi-Tenancy, Promoção e GitOps — [documentação detalhada](./docs/funcionalidades/07-governanca-multitenancy-promocao-e-gitops.md)

- **Autenticação OIDC/JWT, RBAC e Aprovação 4-Olhos (`/approvals`):** Resource Server OAuth2/JWT (`Spring Security 7.2`) com 5 perfis (`VIEWER`, `AUTHOR`, `APPROVER`, `OPERATOR`, `ADMIN`), *fail-fast* em produção (`ProdSecurityGuard`) e fluxo *Maker-Checker* (`ChangeRequest`) bloqueando autoaprovação (`403 SELF_APPROVAL_FORBIDDEN`) e validando frescor/checksum antes de efetivar publicações, rollbacks, experimentos ou promoções.
- **Multi-Tenancy Lógico Retrocompatível (`/tenants`):** isolamento completo por `tenantId` em APIs, índices compostos MongoDB, caches, heartbeats e filtros Kafka dos runtimes, com validação *fail-closed* de `X-Tenant-Id` frente ao JWT em produção e migração transparente de legados para `"default"`.
- **Promoção Multi-Ambiente Assinada (`/promotions`):** exportação e importação de pacotes canônicos imutáveis (`DEV → HML → PRD`) assinados criptograficamente (`Ed25519` ou `HMAC-SHA256`), validando integridade SHA-256 e existência prévia de conectores e modelos ML dependentes no ambiente destino.
- **GitOps Declarativo e Repositórios Satélites Portal-First (`/gitops`):** sincronização via webhooks assinados (`HMAC-SHA256` em tempo constante) e idempotentes por `commitSha` (gerando apenas `DRAFT` ou `ChangeRequest`), complementada pelos repositórios satélites oficiais de deploy para AKS/EKS ([Asabiel/motor-exemplo](https://github.com/Asabiel/motor-exemplo) e [Asabiel/motor-exemplo-dm](https://github.com/Asabiel/motor-exemplo-dm)).

### 8. Operação por Tarefa, Observabilidade e Continuidade Kubernetes Multi-Nó — [documentação detalhada](./docs/funcionalidades/08-operacao-observabilidade-e-continuidade-k8s.md)

- **Portal Único por Tarefa (`/overview`):** interface Angular 22.3 (Zoneless, Signals, `OnPush`, `pt-BR`) com seletor global de tenant, 13 destinos organizados em 4 áreas (*Operação*, *Autoria*, *Governança* e *Administração*), navegação acessível por teclado e layout responsivo (`320px` a `1440px`).
- **Topologia Reativa, Janela de `60s` e Conciliação de Rodadas (`/topology`):** painel em tempo real de instâncias `NATIVE` e `APACHE_KIE_DMN` (`ONLINE`/`OFFLINE`, `SYNCHRONIZED`/`OUT_OF_SYNC`), contador *lock-free* de execuções no último minuto (`SlidingWindowCounter`), priorização de incidentes, filtros compartilháveis por URL e leitura de rodadas de carga HTTP/Kafka ordenadas pelo `p95` até a decisão.
- **Alta Disponibilidade Kubernetes, Continuidade e Evidências (`/continuity`, `/evidence`):** containers JRE 25 não-root (`UID/GID 10001`, `readOnlyRootFilesystem: true`), probes `liveness` e `readiness` desacopladas (`snapshotReadiness`), *graceful shutdown* com evento monotônico `SHUTDOWN`, *claim lease* atômico de Outbox (`30s`) para múltiplas réplicas do `control-plane`, métricas Prometheus (`/actuator/prometheus`), manifestos Kustomize (`base` + `overlays/{dev,prod}`), painel de distribuição por nós/réplicas, ensaio automatizado em Kind ([continuidade-kind.md](./docs/continuidade-kind.md)) com inspeção local em `/evidence` e demo de carga `4 × 50 TPS` ([demo-4-motores/](./demo-4-motores/README.md)).

---

## Navegação do Projeto

- **Checkpoint Atual da Sessão:** [estado-sessao.md](./contexto/estado-sessao.md)
- **Contexto de Negócio:** [visao-produto.md](./contexto/visao-produto.md), [personas.md](./contexto/personas.md), [regras-negocio.md](./contexto/regras-negocio.md), [glossario-dominio.md](./contexto/glossario-dominio.md)
- **Épicos:** [EP-001](./contexto/epicos/EP-001-portal-parametrizacao-regras.md), [EP-002](./contexto/epicos/EP-002-runtime-isolado-sincrono-observabilidade.md), [EP-003](./contexto/epicos/EP-003-motor-decisao-apache-kie-dmn.md), [EP-004](./contexto/epicos/EP-004-observabilidade-telemetria-execucao-portal.md), [EP-005](./contexto/epicos/EP-005-prontidao-kubernetes-alta-disponibilidade.md), [EP-006](./contexto/epicos/EP-006-seguranca-mudanca-e-governanca.md), [EP-007](./contexto/epicos/EP-007-experimentacao-segura-e-explicabilidade.md), [EP-008](./contexto/epicos/EP-008-escala-eventos-analytics-e-conectividade.md) e [EP-009](./contexto/epicos/EP-009-decision-intelligence-hibrida-e-ciclo-multi-ambiente.md)
- **ADRs do Projeto:** [ADR-0001](./contexto/adrs/ADR-0001-arquitetura-multimodulo-control-execution-plane.md), [ADR-0002](./contexto/adrs/ADR-0002-modelo-regras-outbox-fanout-runtime.md), [ADR-0003](./contexto/adrs/ADR-0003-motor-apache-kie-dmn.md), [ADR-0004](./contexto/adrs/ADR-0004-prontidao-kubernetes-multi-no.md), [ADR-0005](./contexto/adrs/ADR-0005-autenticacao-oidc-rbac-maker-checker.md), [ADR-0006](./contexto/adrs/ADR-0006-experimentos-shadow-champion-challenger.md), [ADR-0007](./contexto/adrs/ADR-0007-trilha-auditoria-lgpd-e-analytics-assincrono.md), [ADR-0008](./contexto/adrs/ADR-0008-gateway-central-e-avaliacao-assincrona-kafka.md), [ADR-0009](./contexto/adrs/ADR-0009-conectores-enriquecimento-ssrf-resiliencia.md), [ADR-0010](./contexto/adrs/ADR-0010-modelos-preditivos-ml-pmml-onnx-gridfs.md), [ADR-0011](./contexto/adrs/ADR-0011-assistente-autoria-ia-e-contrafactuais-deterministicos.md) e [ADR-0012](./contexto/adrs/ADR-0012-multi-tenancy-logico-promocao-assinada-e-gitops.md)
- **Documentação Técnica (`docs/`):** [funcionalidades/](./docs/funcionalidades/01-motores-nativos-tabelas-decisao.md) (8 páginas detalhadas por capacidade), [catalogo-cenarios-variacao-funcionalidades.md](./docs/catalogo-cenarios-variacao-funcionalidades.md) (backlog com 39 cenários de variação), [contratos-rest-control-plane.md](./docs/contratos-rest-control-plane.md), [contratos-rest-engine-runtime.md](./docs/contratos-rest-engine-runtime.md), [contratos-rest-kie-engine-runtime.md](./docs/contratos-rest-kie-engine-runtime.md), [contratos-rest-decision-gateway.md](./docs/contratos-rest-decision-gateway.md), [revalidacao-completa-sistema.md](./docs/revalidacao-completa-sistema.md), [repositorios-exemplo-producao.md](./docs/repositorios-exemplo-producao.md), [boas-decisoes-e-padroes.md](./docs/boas-decisoes-e-padroes.md) e [arquitetura-componentes.drawio](./docs/arquitetura-componentes.drawio)
- **Histórias Concluídas:**
  - [US-001 — Cadastrar motor de decisão e definir contrato de entrada e saída](./historias/concluidas/US-001-cadastrar-motor-decisao.md)
  - [US-002 — Criar e editar tabela de decisão em rascunho com condições JSON e Hit Policy](./historias/concluidas/US-002-editar-tabela-decisao-rascunho.md)
  - [US-003 — Simular execução de regras no Sandbox do portal antes de publicar](./historias/concluidas/US-003-simular-regras-sandbox-portal.md)
  - [US-004 — Publicar versão imutável de regras e distribuir evento via Kafka](./historias/concluidas/US-004-publicar-versao-regras-e-distribuir.md)
  - [US-005 — Executar motor isolado configurável com avaliação síncrona REST e hot-reload](./historias/concluidas/US-005-executar-motor-isolado-avaliacao-rest.md)
  - [US-006 — Registrar heartbeat das instâncias isoladas e visualizar topologia no portal](./historias/concluidas/US-006-heartbeat-topologia-instancias-portal.md)
  - [US-007 — Coleção completa de 3 exemplos de motores (crédito, precificação e antifraude), clientes fictícios e simulações](./historias/concluidas/US-007-colecao-exemplos-motores-simulacao.md)
  - [US-008 — Estrutura de testes E2E integrados com casos da `US-007` gerando evidências de desempenho, resultado e vídeo](./historias/concluidas/US-008-estrutura-testes-e2e-evidencias-desempenho-precisao.md)
  - [US-009 — Área exclusiva DMN (Apache KIE) no Portal e cadastro segregado de motores](./historias/concluidas/US-009-cadastro-motores-kie-dmn-area-portal.md)
  - [US-010 — Editor visual DMN sob demanda e rascunhos seguros (anti-XXE / 512 KB)](./historias/concluidas/US-010-editor-visual-dmn-rascunho-portal.md)
  - [US-011 — Sandbox DMN read-only no Portal (execução DRD e diagnóstico FEEL)](./historias/concluidas/US-011-sandbox-dmn-simulacao-portal.md)
  - [US-012 — Publicação imutável DMN, Embedded Outbox e Kafka](./historias/concluidas/US-012-publicacao-imutavel-dmn-outbox-kafka.md)
  - [US-013 — Novo microsserviço isolado `kie-engine-runtime` (pré-compilação em hot-reload)](./historias/concluidas/US-013-executar-motor-isolado-apache-kie-runtime.md)
  - [US-014 — Heartbeat `APACHE_KIE_DMN` e topologia dedicada no Portal](./historias/concluidas/US-014-heartbeat-topologia-instancias-portal.md)
  - [US-015 — Exemplos DMN (DRD + Scorecard `COLLECT SUM`) e suíte E2E comparativa](./historias/concluidas/US-015-exemplos-dmn-benchmark-e2e-evidencias.md)
  - [US-016 — Exibir quantidade de execuções no último minuto por instância e por motor no Portal](./historias/concluidas/US-016-exibir-execucoes-ultimo-minuto-topologia-portal.md)
  - [US-017 — Preparar motores (nativo e Apache KIE) e Control Plane para Kubernetes multi-nó](./historias/concluidas/US-017-prontidao-kubernetes-multi-no-motores.md)
  - [US-018 — Realizar rollback imutável em 1 clique e visualizar diff estrutural entre versões](./historias/concluidas/US-018-rollback-um-clique-e-diff-visual-versoes.md)
  - [US-019 — Executar análise estática de qualidade de regras (gaps, overlaps e redundâncias)](./historias/concluidas/US-019-analise-estatica-qualidade-regras-gaps-overlaps.md)
  - [US-020 — Manter suíte de testes de regressão (JSON/CSV e .scesim) como gate de publicação](./historias/concluidas/US-020-suite-testes-regressao-gate-publicacao.md)
  - [US-021 — Implementar autenticação OIDC/JWT, RBAC e aprovação 4-olhos (Maker-Checker)](./historias/concluidas/US-021-autenticacao-oidc-rbac-aprovacao-quatro-olhos.md)
  - [US-022 — Executar experimentos em Shadow Mode e Champion/Challenger com split de tráfego](./historias/concluidas/US-022-shadow-mode-e-champion-challenger-split-trafego.md)
  - [US-023 — Executar backtesting e simulação em lote (What-If) com matriz de impacto](./historias/concluidas/US-023-backtesting-e-simulacao-em-lote-what-if.md)
  - [US-024 — Persistir trilha de auditoria (LGPD) e exibir Decision Trace visual no Portal](./historias/concluidas/US-024-trilha-auditoria-persistida-decision-trace-visual.md)
  - [US-025 — Suportar avaliação assíncrona via Kafka e Gateway central stateless de roteamento](./historias/concluidas/US-025-execucao-assincrona-kafka-e-gateway-central-roteamento.md)
  - [US-026 — Exibir Decision Analytics (hit-rate por regra, regras mortas e alertas de drift)](./historias/concluidas/US-026-decision-analytics-hit-rate-e-deteccao-drift.md)
  - [US-027 — Gerenciar conectores de enriquecimento de dados pré-avaliação com cache e fallback](./historias/concluidas/US-027-enriquecimento-dados-conectores-cache-fallback.md)
  - [US-028 — Integrar modelos preditivos ML (PMML e ONNX) versionados às decisões](./historias/concluidas/US-028-modelos-preditivos-ml-integrados-pmml-onnx.md)
  - [US-029 — Oferecer assistente de autoria por IA (somente DRAFT) e análise contrafactual no Sandbox](./historias/concluidas/US-029-assistente-autoria-ia-e-explicacoes-contrafactuais.md)
  - [US-030 — Suportar multi-tenancy lógico, pacotes de promoção assinados (DEV→HML→PRD) e GitOps](./historias/concluidas/US-030-promocao-multi-ambiente-multi-tenancy-gitops.md)
  - [US-031 — Medir a decisão assíncrona (`EP-010`)](./historias/concluidas/US-031-correlacao-kafka.md)
  - [US-032 — Acompanhar totais por rodada (`EP-010`)](./historias/concluidas/US-032-totais-da-rodada.md)
  - [US-033 — Medir continuidade e propagação (`EP-010`)](./historias/concluidas/US-033-continuidade-kind.md)
  - [US-034 — Investigar incidentes na Topologia (`EP-010`)](./historias/concluidas/US-034-topologia-operacional.md)
  - [US-035 — Portal por tarefa (`EP-011`)](./historias/concluidas/US-035-portal.md)
- **Histórias em Backlog:** *(todas as histórias `US-001` a `US-035` / `EP-001` a `EP-011` concluídas)*
- **Operação, continuidade e portal:** [EP-010](./contexto/epicos/EP-010-operacao.md), [EP-011](./contexto/epicos/EP-011-portal.md), [continuidade-kind.md](./docs/continuidade-kind.md), [portal.md](./docs/portal.md) e [estado-sessao.md](./contexto/estado-sessao.md).
- **Manifestos Kubernetes (`US-017`):** [infra/k8s/README.md](./infra/k8s/README.md) (Kustomize `base/` + `overlays/{dev,prod}`)
- **Repositórios Satélites de Produção (AKS/EKS — Portal-First):** [Asabiel/motor-exemplo](https://github.com/Asabiel/motor-exemplo) (`NATIVE`) e [Asabiel/motor-exemplo-dm](https://github.com/Asabiel/motor-exemplo-dm) (`APACHE_KIE_DMN`) — guia e matriz de sincronização obrigatória em [repositorios-exemplo-producao.md](./docs/repositorios-exemplo-producao.md)
- **Coleção de Exemplos & Simulação (`US-007` & `US-015`):** [exemplos/](./exemplos/README.md) (nativos + `exemplos/dmn/` `credito-scorecard-dmn` e `elegibilidade-seguro-dmn` + collections Insomnia v4)
- **Suíte E2E Integrada & Evidências (`US-008` & `US-015`):** [executar-e2e-us007.ps1](./e2e-suite/executar-e2e-us007.ps1), [evidencias-e2e/README.md](./evidencias-e2e/README.md), [executar-e2e-us015.ps1](./e2e-suite/executar-e2e-us015.ps1) e [evidencias-e2e-dmn/README.md](./evidencias-e2e-dmn/README.md) (`quadro-desempenho-dmn.md`, `resultado-execucao-dmn.md`, `navegacao-portal-dmn.webm`)
- **Demo Reutilizável de Carga (4 Motores @ 50 TPS cada — Sync + Async):** [demo-4-motores/README.md](./demo-4-motores/README.md) (`executar-demo-4-motores.ps1` + JMeter `demo-4-motores-50tps.jmx`)
- **Catálogo e Demos de Variações de Funcionalidades:** [catalogo-cenarios-variacao-funcionalidades.md](./docs/catalogo-cenarios-variacao-funcionalidades.md) (`11/39` automatizados) e [demos-variacoes/README.md](./demos-variacoes/README.md) (Categoria 1 `NATIVE` e Categoria 2 `APACHE_KIE_DMN`)
- **Aplicações:** [apps/backend/](./apps/backend/README.md) e [apps/frontend/](./apps/frontend/README.md)
- **Changelog do Produto:** [CHANGELOG.md](./CHANGELOG.md)

---

## Como Executar Localmente (Quickstart)

1. **Subir infraestrutura compartilhada (MongoDB 8, Kafka 4.2.2 KRaft, Kafbat UI `:8085`, Mongo Express `:8086`):**
   ```powershell
   docker compose -f infra/local/docker-compose.yml up -d
   ```
2. **Subir o Control Plane Backend (`:8080`, perfil `local` com JDK 25):**
   ```powershell
   $env:JAVA_HOME = 'C:\Program Files\Java\jdk-25'
   $env:Path = "$env:JAVA_HOME\bin;$env:Path"
   Set-Location Produtos\plataforma-decisao\apps\backend
   .\mvnw.cmd -pl decision-core install "-DskipTests"
   .\mvnw.cmd -pl control-plane spring-boot:run "-Dspring-boot.run.profiles=local"
   ```
3. **Subir o Portal Frontend Angular (`:4200` com proxy `/api` -> `:8080`):**
   ```powershell
   Set-Location Produtos\plataforma-decisao\apps\frontend
   npm.cmd start
   ```
4. **Subir instâncias isoladas do Execution Plane (`engine-runtime` — `:8081+`, opcional via processo ou Compose):**
   ```powershell
   # Opção A — Processo único local (PowerShell)
   $env:ENGINE_KEY = 'elegibilidade-credito'; $env:INSTANCE_ID = 'credito-local-1'; $env:SERVER_PORT = '8081'
   Set-Location Produtos\plataforma-decisao\apps\backend
   .\mvnw.cmd -pl engine-runtime spring-boot:run "-Dspring-boot.run.profiles=local"

   # Opção B — Multi-instância containerizada (2x elegibilidade-credito + 1x alerta-fraude)
   docker compose -f Produtos/plataforma-decisao/infra/local/docker-compose.runtimes.yml up -d --build
   ```
5. **Validar saúde consolidada (na raiz do repositório):**
   ```powershell
   powershell -NoProfile -ExecutionPolicy Bypass -File .agents/skills/rodar-projeto-local/scripts/healthcheck-local.ps1 -Projeto plataforma-decisao
   ```

---

## Padrões Globais de Engenharia

Este projeto segue integralmente o Cofre Global e o fluxo SDLC assistido por IA:
- [MOC.md](../../vault/00-indice/MOC.md)
- [fluxo-sdlc-ia.md](../../vault/00-indice/fluxo-sdlc-ia.md)
- [Infraestrutura Local Compartilhada](../../infra/local/docker-compose.yml)
