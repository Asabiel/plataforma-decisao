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
│       └── publication/           # RuleSnapshotChecksum e DmnSnapshotChecksum (SHA-256 canônico determinístico)
├── control-plane/                 # Portal API (:8080) — Arquitetura Hexagonal
│   └── src/main/java/com/plataformadecisao/controlplane/
│       ├── ControlPlaneApplication.java
│       ├── engine/                # US-001: Motores e contratos (/api/v1/engines)
│       ├── ruleset/               # US-002: Rascunhos (DRAFT) de Tabela de Decisão (/api/v1/engines/{engineKey}/draft) e compatibilidade RN-011
│       ├── sandbox/               # US-003: Simulação stateless/read-only no Sandbox (/api/v1/engines/{engineKey}/simulate)
│       ├── publication/           # US-004: Publicação imutável (/publish, /versions*), Embedded Outbox (rule_snapshots), Idempotency-Key e Kafka 4.x
│       ├── topology/              # US-006: Ingestão de heartbeats (runtime_instances), cálculo ONLINE/OFFLINE/DEFASADA (RN-010), DLT e API /api/v1/topology
│       └── kiedmn/                # US-009..US-012: Domínio segregado Apache KIE DMN (/api/v1/kie-engines, kie_engines, /draft anti-XXE 512 KB em kie_drafts, /simulate Sandbox DRD/FEEL, /publish + /versions* com Embedded Outbox em kie_snapshots, kie_idempotency_keys e Kafka 4.x)
├── engine-runtime/                # Execution Plane Isolado (:8081+) — Zero MongoDB, Arquitetura Hexagonal (US-005/US-006)
│   ├── Dockerfile                 # Multi-stage JDK 25 -> JRE 25 + curl healthcheck
│   └── src/main/java/com/plataformadecisao/runtime/
│       ├── EngineRuntimeApplication.java
│       ├── evaluation/            # US-005: domain (RuntimeIdentity, InMemoryAtomicSnapshotStore), application (RuntimeEvaluationService, SnapshotLifecycleService), adapters (EvaluationController, RulePublishedKafkaListener fan-out/DLT, ControlPlaneRestClientAdapter) e config (RuntimeStartupBootstrap, RuntimeHealthIndicator, Micrometer)
│       └── heartbeat/             # US-006: RuntimeHeartbeat, HeartbeatEmissionService (RN-008), KafkaHeartbeatPublisherAdapter, HeartbeatScheduler e ImmediateHeartbeatOnReloadHook
└── kie-engine-runtime/            # Execution Plane Isolado Apache KIE DMN (:8081+ / :8091..:8093 Compose) — Zero MongoDB (US-013/US-014)
    ├── Dockerfile                 # Multi-stage JDK 25 -> JRE 25 não-root + HEALTHCHECK /actuator/health
    └── src/main/java/com/plataformadecisao/kieruntime/
        ├── KieEngineRuntimeApplication.java
        ├── evaluation/            # US-013: domain (KieRuntimeIdentity, CompiledKieSnapshotMetadata, portas incl. KieSnapshotActivatedHookPort), application (KieSnapshotLifecycleService, KieRuntimeEvaluationService), adapters (KieDmnCompilerAdapter anti-XXE/512 KB, CompiledKieDmnEvaluatorAdapter, InMemoryAtomicKieSnapshotStore, KieRulePublishedKafkaListener/DLT, ControlPlaneKieRestClientAdapter, KieEvaluationController, PayloadSizeLimitFilter 64 KB) e config (KieRuntimeStartupBootstrap, KieRuntimeHealthIndicator, Prometheus)
        └── heartbeat/             # US-014: KieRuntimeHeartbeat (engineType=APACHE_KIE_DMN), KieHeartbeatEmissionService (RN-008), KafkaKieHeartbeatPublisherAdapter, KieHeartbeatScheduler e ImmediateKieHeartbeatOnReloadHook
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
- `GET /api/v1/topology?engineKey=&engineType=NATIVE|APACHE_KIE_DMN&status=&syncStatus=` — Consulta visão consolidada da topologia de motores e instâncias em execução com chave composta `(engineType, engineKey)` (`ONLINE`/`OFFLINE`, `SYNCHRONIZED`/`OUT_OF_SYNC`/`NO_PUBLISHED_VERSION`) conforme `RN-010` e `RN-016`
- `GET /api/v1/engines/{engineKey}/instances` — Lista instâncias `NATIVE` observadas para o motor cadastrado (`404 ENGINE_NOT_FOUND` se inexistente)
- `GET /api/v1/kie-engines/{engineKey}/instances` — Lista instâncias `APACHE_KIE_DMN` observadas para o motor DMN cadastrado (`404 KIE_ENGINE_NOT_FOUND` se inexistente)
- `POST /api/v1/kie-engines`, `GET /api/v1/kie-engines`, `GET /api/v1/kie-engines/{engineKey}`, `PUT /api/v1/kie-engines/{engineKey}` — API segregada para gerenciamento de motores `APACHE_KIE_DMN` (`US-009`, `ADR-0003`, `RN-013`) na coleção `kie_engines`
- `GET /api/v1/kie-engines/{engineKey}/draft`, `PUT /api/v1/kie-engines/{engineKey}/draft` — Consulta e salva rascunhos `.dmn` em `kie_drafts` (`US-010`, `RN-014`) com teto de `524.288` bytes (`512 KB`), defesa anti-XXE (`DMN_SECURITY_VIOLATION`), compilação `kie-dmn-core` e extração de `modelSummary` (`decisionNames`, `inputDataNames`)
- `POST /api/v1/kie-engines/{engineKey}/simulate` — Sandbox DMN *stateless* e *read-only* (`US-011`, `RN-006`, `RN-013`, `RN-014`): compila e executa o DRD via `KieDmnEvaluatorAdapter` (`kie-dmn-core`), suporta `target: DRAFT | PUBLISHED` (`MongoKiePublishedSnapshotReaderAdapter`), seleção opcional por `decisionNames`, diagnóstico de mensagens FEEL e normalização numérica/temporal para Jackson 3
- `POST /api/v1/kie-engines/{engineKey}/publish`, `GET /api/v1/kie-engines/{engineKey}/versions`, `GET /versions/latest`, `GET /versions/{versionNumber}` — Publicação imutável DMN (`US-012`, `RN-006`, `RN-007`, `RN-013`, `RN-014`) com revalidação anti-XXE/`512 KB`, SHA-256 (`DmnSnapshotChecksum`), idempotência (`kie_idempotency_keys` 24h), sequência em `kie_engines.publishedVersionSequence`, Embedded Outbox (`kie_snapshots`) + scheduler e tópico Kafka dedicado `plataforma-decisao.kie.rules.published.v1` (`PUT`/`PATCH`/`DELETE` recusam com `405 Method Not Allowed`)
- **OpenAPI / Swagger UI (perfil `local`):** `/v3/api-docs` e `/swagger-ui.html`
- **Actuator Health & Métricas:** `/actuator/health` (incluindo indicador `kieDmn` validando `org.kie:kie-dmn-core:10.2.0`) e métricas Micrometer (`plataforma_decisao_publications_total`, `plataforma_decisao_outbox_pending`, `plataforma_decisao_instances_online`, `plataforma_decisao_instances_offline`, `plataforma_decisao_instances_out_of_sync`)
- **Erros:** `ProblemDetail` (RFC 9457, `application/problem+json`) com `code`, `correlationId`, `timestamp` e `errors`.

---

## Endpoints e Operação (`engine-runtime` `:8081+`, `US-005` / `US-006`)

Documentação completa em [contratos-rest-engine-runtime.md](../../docs/contratos-rest-engine-runtime.md).

- `POST /api/v1/evaluate` — Avaliação síncrona *lock-free* em memória (`InMemoryAtomicSnapshotStore` + `DecisionTableEvaluator`) com limite de `65.536` bytes (`200 OK`, `400 VALIDATION_ERROR`, `422 INVALID_EVALUATION_INPUT`, `503 ENGINE_NOT_READY`)
- `GET /api/v1/runtime/info` — Consulta `engineKey`, `instanceId`, `snapshotLoaded`, `activeVersion`, `checksumSha256`, `loadedAt` e `startedAt`
- **Bootstrap, Hot-Reload & Heartbeat Kafka:** `RuntimeStartupBootstrap` (`GET /versions/latest` com retentativa assíncrona se Control Plane offline), `@KafkaListener` fan-out (`group.id = plataforma-decisao.engine-runtime.<ENGINE_KEY>.<INSTANCE_ID>`) com isolamento `RN-007`, SHA-256, cache LRU de `1.000` `eventId`s e DLT `plataforma-decisao.rules.published.v1-dlt`; mais `HeartbeatScheduler` (padrão `10s`) e `ImmediateHeartbeatOnReloadHook` publicando em `plataforma-decisao.runtime.heartbeat.v1` preservando autonomia síncrona (`RN-008`)
- **Healthcheck & Métricas:** `/actuator/health` (`RuntimeHealthIndicator` `UP` pré-publicação), `/actuator/prometheus` (`plataforma_decisao_active_rule_version`, `plataforma_decisao_evaluations_total`, `plataforma_decisao_evaluation_duration_seconds`) e `/swagger-ui.html`
- **Multi-instância Docker:** `.\Produtos\plataforma-decisao\infra\local\docker-compose.runtimes.yml` (`:8081`, `:8082` para `elegibilidade-credito` e `:8083` para `alerta-fraude`)

---

## Endpoints e Operação (`kie-engine-runtime` `:8081+`, `US-013`)

Documentação completa em [contratos-rest-kie-engine-runtime.md](../../docs/contratos-rest-kie-engine-runtime.md).

- `POST /api/v1/evaluate` — Avaliação síncrona *lock-free* sobre modelo DMN pré-compilado (`CompiledKieDmnEvaluatorAdapter` + `kie-dmn-core:10.2.0`), suportando filtro opcional `decisionNames`, limite `65.536` bytes (`PayloadSizeLimitFilter`) e zero parsing XML no caminho crítico (`RN-015`). Retorna `200 OK`, `400 VALIDATION_ERROR`, `503 ENGINE_NOT_READY` ou `500 INTERNAL_ERROR` (`ProblemDetail` RFC 9457).
- `GET /api/v1/runtime/info` — Consulta `engineKey`, `engineType=APACHE_KIE_DMN`, `instanceId`, `snapshotLoaded`, `activeVersion`, `checksumSha256`, `modelNamespace`, `modelName`, `decisionCount`, `compilationTimeMs`, `loadedAt` e `startedAt`.
- **Bootstrap & Hot-Reload Kafka:** `KieRuntimeStartupBootstrap` (`GET /api/v1/kie-engines/{engineKey}/versions/latest` com retentativa assíncrona se Control Plane offline), `@KafkaListener` fan-out (`group.id = plataforma-decisao.kie-engine-runtime.<ENGINE_KEY>.<INSTANCE_ID>`), isolamento `RN-007`, verificação SHA-256 (`DmnSnapshotChecksum`), anti-XXE/`<= 512 KB` (`RN-014`), cache LRU `1.000` `eventId`s e DLT `plataforma-decisao.kie.rules.published.v1-dlt`.
- **Healthcheck & Métricas Prometheus:** `/actuator/health` (`KieRuntimeHealthIndicator` `UP` pré-publicação), `/actuator/prometheus` (`plataforma_decisao_kie_active_rule_version`, `plataforma_decisao_kie_evaluations_total`, `plataforma_decisao_kie_evaluation_duration_seconds`, `plataforma_decisao_kie_compilation_duration_seconds`, `plataforma_decisao_kie_reloads_total`) e `/swagger-ui.html`.

---

## Comandos Padrão (PowerShell com JDK 25)

Caso `JAVA_HOME` global aponte para outra versão, exporte o JDK 25 na sessão antes de executar o wrapper:

```powershell
$env:JAVA_HOME = 'C:\Program Files\Java\jdk-25'
$env:Path = "$env:JAVA_HOME\bin;$env:Path"
```

- **Rodar Control Plane (perfil `local`):** `.\mvnw.cmd -pl decision-core install "-DskipTests"; .\mvnw.cmd -pl control-plane spring-boot:run "-Dspring-boot.run.profiles=local"`
- **Rodar Engine Runtime isolado (perfil `local`):** `$env:ENGINE_KEY='elegibilidade-credito'; $env:SERVER_PORT='8081'; .\mvnw.cmd -pl engine-runtime spring-boot:run "-Dspring-boot.run.profiles=local"`
- **Rodar KIE Engine Runtime isolado (perfil `local`):** `$env:ENGINE_KEY='credito-scorecard-dmn'; $env:SERVER_PORT='8091'; .\mvnw.cmd -pl kie-engine-runtime spring-boot:run "-Dspring-boot.run.profiles=local"`
- **Testes unitários e WebMvc (`*Test.java`):** `.\mvnw.cmd test`
- **Testes unitários + integração Testcontainers (`*IT.java`, requer Docker):** `.\mvnw.cmd verify`
- **Testes de mutação (PITest):** `.\mvnw.cmd test-compile org.pitest:pitest-maven:mutationCoverage`
- **Empacotamento:** `.\mvnw.cmd package "-DskipTests"`

---

## Qualidade Validada (`US-001` a `US-014`)

- **Reactor Completo (`.\mvnw.cmd verify -B -o` na `US-014`):** **`351/351`** testes passando (`52` em `decision-core` + `198` unitários/`@WebMvcTest` em `control-plane` + `20` Testcontainers ITs em `control-plane` com `mongo:8` e `apache/kafka:4.2.2` + `40` unitários/`@WebMvcTest` em `engine-runtime` + `1` `EngineRuntimeIT` + `39` unitários/`@WebMvcTest` em `kie-engine-runtime` + `1` `KieEngineRuntimeIT`), `0` falhas, `0` erros, `0` skips — incluindo não-colisão entre motores homônimos `NATIVE` e `APACHE_KIE_DMN`, migração de índices compostos `(engineType, engineKey, instanceId)`, fallback legado `NATIVE`, filtro `?engineType=`, rota `/api/v1/kie-engines/{engineKey}/instances`, DLT para `engineType` inválido e emissão imediata de heartbeat `APACHE_KIE_DMN` pós-reload.
- **Testes de Mutação PITest:**
  - `kie-engine-runtime` (`US-014` — `evaluation` + `heartbeat`): **88%** *mutation score* (`87/99` mutantes mortos, Line Coverage **`242/242 = 100%`**, `0` sem cobertura, *test strength* `88%`).
  - `control-plane` (`US-014` — inclui `topology` composta): **86%** *mutation score* (`538/624` mutantes mortos, Line Coverage `1410/1422 = 99%`, *test strength* `87%`).
  - `decision-core` (`US-012` — inalterado desde `US-012`): **83%** *mutation score* (`231/279` mutantes mortos, Line Coverage `654/691 = 95%`, *test strength* `84%`).
  - `engine-runtime` (baseline `US-006`; apenas adição retrocompatível de `engineType=NATIVE` na `US-014`): **90%** *mutation score* (`57/63`, Line Coverage `202/202 = 100%`).
- **Build de Containers Docker (`US-013`):** `docker build -f kie-engine-runtime/Dockerfile` (`exit 0`) e `docker build -f engine-runtime/Dockerfile` (`exit 0`) validados com o reactor de 4 módulos.
- **Pureza Hexagonal & Isolamento:** `0` imports proibidos (`org.springframework`, `org.kie`, `org.drools`, `tools.jackson`, `com.fasterxml.jackson`, `org.bson`, `jakarta.validation`, `javax.xml`, `org.xml`) em `decision-core` e nos pacotes `{domain,application}` de `control-plane` (incluindo `kiedmn/`), `engine-runtime` e `kie-engine-runtime`; `0` dependências MongoDB em `engine-runtime` e `kie-engine-runtime` (`dependency:tree`).
