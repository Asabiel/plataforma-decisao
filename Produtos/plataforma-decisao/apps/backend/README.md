# Backend (`apps/backend/`) — Java 25 + Spring Boot 4.2.0

Reactor Maven multi-módulo da **Plataforma Interna de Decisão** (conforme [ADR-0001](../../contexto/adrs/ADR-0001-arquitetura-multimodulo-control-execution-plane.md)), utilizando **Java 25 LTS**, **Spring Boot 4.2.0**, **Spring Data MongoDB**, **Jackson 3** (`tools.jackson.*`), **JUnit 6** e **PITest 1.30.2**.

---

## Estrutura Multi-Módulo (Arquitetura Hexagonal)

```text
apps/backend/
├── pom.xml                        # Reactor pai (Java 25, Spring Boot 4.2.0, PITest 1.30.2)
├── mvnw / mvnw.cmd                # Maven Wrapper
├── decision-core/                 # Núcleo puro Java 25 (zero dependências Spring/Mongo/Jackson)
│   └── src/main/java/com/plataformadecisao/core/
│       ├── engine/                # EngineKey, EngineContract, FieldType, definições e exceções
│       ├── rule/                  # RuleDefinition, DecisionTableDefinition, DecisionRule, RuleCondition, HitPolicy, ConditionOperator, NumericValues, RuleContractValidator
│       ├── evaluation/            # InputPayloadValidator, DecisionTableEvaluator, RuleEvaluator e Traces de avaliação
│       └── publication/           # RuleSnapshotChecksum (SHA-256 canônico determinístico)
├── control-plane/                 # Portal API (:8080) — Arquitetura Hexagonal
│   └── src/main/java/com/plataformadecisao/controlplane/
│       ├── ControlPlaneApplication.java
│       ├── engine/                # US-001: Motores e contratos (/api/v1/engines)
│       ├── ruleset/               # US-002: Rascunhos (DRAFT) de Tabela de Decisão (/api/v1/engines/{engineKey}/draft) e compatibilidade RN-011
│       ├── sandbox/               # US-003: Simulação stateless/read-only no Sandbox (/api/v1/engines/{engineKey}/simulate)
│       └── publication/           # US-004: Publicação imutável (/publish, /versions*), Embedded Outbox (rule_snapshots), Idempotency-Key e Kafka 4.x
└── engine-runtime/                # Execution Plane Isolado (:8081+) — Zero MongoDB, Arquitetura Hexagonal (US-005)
    ├── Dockerfile                 # Multi-stage JDK 25 -> JRE 25 + curl healthcheck
    └── src/main/java/com/plataformadecisao/runtime/
        ├── EngineRuntimeApplication.java
        └── evaluation/            # domain (RuntimeIdentity, InMemoryAtomicSnapshotStore via Port), application (RuntimeEvaluationService, SnapshotLifecycleService), adapters (EvaluationController, RulePublishedKafkaListener fan-out/DLT, ControlPlaneRestClientAdapter) e config (RuntimeStartupBootstrap, RuntimeHealthIndicator, Micrometer)
```

---

## Endpoints e Documentação (Control Plane `:8080`)

- `POST /api/v1/engines` — Cadastra motor e contrato de entrada/saída (`201 Created` + header `Location`)
- `GET /api/v1/engines?page=0&size=20&sort=createdAt,desc&search=` — Lista motores paginados
- `GET /api/v1/engines/{engineKey}` — Consulta detalhes do motor
- `PUT /api/v1/engines/{engineKey}` — Atualiza metadados e contrato (controle otimista via `version` e proteção de rascunho ativo `409 RN-011`)
- `GET /api/v1/engines/{engineKey}/draft` — Consulta o rascunho (`DRAFT`) ativo de Tabela de Decisão do motor (`200 OK` ou `404 DRAFT_NOT_FOUND`)
- `PUT /api/v1/engines/{engineKey}/draft` — Cria (`version: null`) ou atualiza (`version >= 0`) o rascunho de Tabela de Decisão validando contrato (`RN-003`), operadores/tipos (`RN-012`) e fallback único (`RN-004`)
- `POST /api/v1/engines/{engineKey}/simulate` — Executa simulação *stateless* e *read-only* contra `DRAFT` (padrão) ou `PUBLISHED`, retornando saída, rastro de condições e `evaluationTimeMs` (`RN-004`, `RN-005`, `RN-009`, `RN-012`)
- `POST /api/v1/engines/{engineKey}/publish` — Publica snapshot imutável sequencial (`RN-002`, `RN-006`) com controle otimista (`expectedDraftVersion`), proteção por `Idempotency-Key` (TTL 24h) e Embedded Outbox para o tópico Kafka `plataforma-decisao.rules.published.v1` (`201 Created` ou `200 OK` em replay)
- `GET /api/v1/engines/{engineKey}/versions?page=0&size=20` — Lista histórico paginado decrescente de versões publicadas
- `GET /api/v1/engines/{engineKey}/versions/latest` e `GET /api/v1/engines/{engineKey}/versions/{versionNumber}` — Consultam snapshot completo *read-only* (`PUT`/`PATCH`/`DELETE` retornam `405 Method Not Allowed`)
- **OpenAPI / Swagger UI (perfil `local`):** `/v3/api-docs` e `/swagger-ui.html`
- **Actuator Health & Métricas:** `/actuator/health` e métricas Micrometer (`plataforma_decisao_publications_total`, `plataforma_decisao_outbox_pending`)
- **Erros:** `ProblemDetail` (RFC 9457, `application/problem+json`) com `code`, `correlationId`, `timestamp` e `errors`.

---

## Endpoints e Operação (`engine-runtime` `:8081+`, `US-005`)

Documentação completa em [contratos-rest-engine-runtime.md](../../docs/contratos-rest-engine-runtime.md).

- `POST /api/v1/evaluate` — Avaliação síncrona *lock-free* em memória (`InMemoryAtomicSnapshotStore` + `DecisionTableEvaluator`) com limite de `65.536` bytes (`200 OK`, `400 VALIDATION_ERROR`, `422 INVALID_EVALUATION_INPUT`, `503 ENGINE_NOT_READY`)
- `GET /api/v1/runtime/info` — Consulta `engineKey`, `instanceId`, `snapshotLoaded`, `activeVersion`, `checksumSha256`, `loadedAt` e `startedAt`
- **Bootstrap & Hot-Reload Kafka:** `RuntimeStartupBootstrap` (`GET /versions/latest` com retentativa assíncrona se Control Plane offline) + `@KafkaListener` fan-out (`group.id = plataforma-decisao.engine-runtime.<ENGINE_KEY>.<INSTANCE_ID>`), isolamento `RN-007`, verificação SHA-256, cache LRU de `1.000` `eventId`s e `DefaultErrorHandler` com `DeadLetterPublishingRecoverer` para `plataforma-decisao.rules.published.v1-dlt`
- **Healthcheck & Métricas:** `/actuator/health` (`RuntimeHealthIndicator` `UP` pré-publicação), `/actuator/prometheus` (`plataforma_decisao_active_rule_version`, `plataforma_decisao_evaluations_total`, `plataforma_decisao_evaluation_duration_seconds`) e `/swagger-ui.html`
- **Multi-instância Docker:** `.\Produtos\plataforma-decisao\infra\local\docker-compose.runtimes.yml` (`:8081`, `:8082` para `elegibilidade-credito` e `:8083` para `alerta-fraude`)

---

## Comandos Padrão (PowerShell com JDK 25)

Caso `JAVA_HOME` global aponte para outra versão, exporte o JDK 25 na sessão antes de executar o wrapper:

```powershell
$env:JAVA_HOME = 'C:\Program Files\Java\jdk-25'
$env:Path = "$env:JAVA_HOME\bin;$env:Path"
```

- **Rodar Control Plane (perfil `local`):** `.\mvnw.cmd -pl decision-core install "-DskipTests"; .\mvnw.cmd -pl control-plane spring-boot:run "-Dspring-boot.run.profiles=local"`
- **Rodar Engine Runtime isolado (perfil `local`):** `$env:ENGINE_KEY='elegibilidade-credito'; $env:SERVER_PORT='8081'; .\mvnw.cmd -pl engine-runtime spring-boot:run "-Dspring-boot.run.profiles=local"`
- **Testes unitários e WebMvc (`*Test.java`):** `.\mvnw.cmd test`
- **Testes unitários + integração Testcontainers (`*IT.java`, requer Docker):** `.\mvnw.cmd verify`
- **Testes de mutação (PITest):** `.\mvnw.cmd test-compile org.pitest:pitest-maven:mutationCoverage`
- **Empacotamento:** `.\mvnw.cmd package "-DskipTests"`

---

## Qualidade Validada (`US-001` a `US-005`)

- **Testes Unitários & `@WebMvcTest` (`.\mvnw.cmd test`):** `185` testes passando (`47` em `decision-core` + `105` em `control-plane` + `33` em `engine-runtime`), `0` falhas, `0` skips.
- **Testes de Mutação PITest:**
  - `decision-core`: **83%** *mutation score* (`228/276` mutantes mortos, Line Coverage `648/681 = 95%`).
  - `control-plane`: **86%** *mutation score* (`214/249` mutantes mortos, Line Coverage `578/586 = 99%`).
  - `engine-runtime`: **96%** *mutation score* (`44/46` mutantes mortos, Line Coverage `152/152 = 100%`, `0` mutantes sem cobertura).
- **Testes de Integração Testcontainers (`.\mvnw.cmd verify` — `EngineControlPlaneIT`, `RuleDraftControlPlaneIT`, `SandboxControlPlaneIT`, `RulePublicationControlPlaneIT` e `EngineRuntimeIT` com `mongo:8` e `apache/kafka:4.2.2` reais):** `12` testes passando (`11` no `control-plane` + `1` no `engine-runtime`, `0` falhas, `0` skips) validando índices MongoDB, precisão `BigDecimal`/`Decimal128`, `$inc`/`$max`, Embedded Outbox, bootstrap HTTP, autonomia offline `RN-008`, isolamento `RN-007`, fan-out multi-réplica, hot-reload monotônico, idempotência e `-dlt`. Total geral: **`197/197`**.
- **Pureza Hexagonal & Isolamento:** `0` imports proibidos (`org.springframework`, `tools.jackson`, `com.fasterxml`, `jakarta.`, `org.bson`) no núcleo e nas camadas `{domain,application}` de `control-plane` e `engine-runtime`; `0` dependências MongoDB em `engine-runtime`.
