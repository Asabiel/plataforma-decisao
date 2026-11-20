---
id: US-005
epico: EP-002
titulo: "Executar motor isolado configurável com avaliação síncrona REST e hot-reload"
status: backlog
prioridade: alta
regras_negocio: [RN-004, RN-005, RN-007, RN-008, RN-009, RN-012]
adrs: [ADR-0001, ADR-0002]
atualizado_em: 2026-11-20
tags: [historia, execution-plane, runtime-isolado, rest, hot-reload]
---

# US-005 — Executar motor isolado configurável com avaliação síncrona REST e hot-reload

> **História Evolutiva em 4 Camadas:** Consulte [quality-gates.md](../../../../vault/04-qualidade/quality-gates.md) para validar DoR e DoD.

---

## Camada 1 — Visão de Negócio (`criar-historia-negocio`)

### 1.1 Contexto e Valor de Negócio
Este é o coração do **Execution Plane**: um runtime template configurável (por exemplo via `ENGINE_KEY=elegibilidade-credito`) que pode ser instanciado em `1..N` containers independentes. Cada container isola completamente seu processamento em memória, garantindo alta performance na API síncrona REST e resiliência mesmo se o Portal ficar offline.

### 1.2 Narrativa da História
- **Como** Engenheiro de Plataforma (`PER-02`) e Sistema Consumidor (`PER-03`)
- **Quero** subir instâncias isoladas do runtime apontando apenas seu `ENGINE_KEY` para avaliar decisões via API REST síncrona (`POST /api/v1/evaluate`) com atualização automática via Kafka
- **Para que** cada domínio tenha isolamento físico de recursos e continue respondendo decisões mesmo durante indisponibilidade do Portal ou sobrecarga de outros motores.

### 1.3 Regras de Negócio Vinculadas
*(Registradas em [regras-negocio.md](../../contexto/regras-negocio.md))*
- `RN-004`: Avaliação `AND` intralinha e fallback.
- `RN-005`: Resolução por *Hit Policy* (`FIRST` ou `PRIORITY`).
- `RN-007`: Cada container carrega e aplica exclusivamente snapshots do seu próprio `ENGINE_KEY`.
- `RN-008`: Autonomia total em memória caso o Control Plane esteja indisponível após carga inicial.
- `RN-009`: Retorno explícito com `matched = false` e saída padrão quando nenhuma regra casar.
- `RN-012`: Validação de entrada e avaliação numérica exata (`BigDecimal`) compatíveis com `FieldType`.

### 1.4 Critérios de Aceite de Negócio
- `CA-01`: Ao iniciar, o container busca o último snapshot `PUBLISHED` referente ao seu `ENGINE_KEY` e o mantém em memória; caso ainda não exista versão publicada, sobe saudável indicando que não há versão ativa.
- `CA-02`: O endpoint `POST /api/v1/evaluate` recebe o payload JSON, valida campos obrigatórios do contrato, avalia a tabela em memória e retorna `output`, `matched`, `appliedRuleId`, `engineKey` e `ruleVersion`.
- `CA-03`: Ao receber no Kafka um evento de nova versão publicada para o seu `ENGINE_KEY`, o container atualiza seu snapshot em memória sem reiniciar e ignora eventos de outros `ENGINE_KEY` (`RN-007`).
- `CA-04`: É possível rodar simultaneamente, por exemplo, 2 containers para `elegibilidade-credito` e 1 container para `alerta-fraude`, cada um respondendo apenas com suas próprias regras.

### 1.5 Escopo, Fora de Escopo e Dependências
- **Inclui:** Aplicação/módulo `engine-runtime` configurável por ambiente, carga inicial, avaliação REST síncrona e listener Kafka de hot-reload.
- **Não inclui (fora de escopo desta fatia):** Avaliação assíncrona via tópicos de entrada/saída no Kafka (próxima fase) e painel de heartbeat (`US-006`).
- **Dependências:** `US-003` (núcleo avaliador) e `US-004` (publicação e evento Kafka).

---

## Camada 2 — Refinamento Técnico / Engenharia de Software (`refinar-historia-tecnica`)

### 2.1 Análise de Impacto Arquitetural
- **Decisões Arquiteturais / ADRs:** [ADR-0001](../../contexto/adrs/ADR-0001-arquitetura-multimodulo-control-execution-plane.md) (módulo independente `engine-runtime` consumindo `decision-core`) e [ADR-0002](../../contexto/adrs/ADR-0002-modelo-regras-outbox-fanout-runtime.md) (fan-out por `INSTANCE_ID`, bootstrap HTTP `GET /versions/latest`, idempotência em memória e DLT sem tópicos de retry por instância).
- **Novo Módulo Maven `engine-runtime` (`Produtos/plataforma-decisao/apps/backend/engine-runtime/`):**
  - Adicionado ao reactor pai `apps/backend/pom.xml` (`<module>engine-runtime</module>`).
  - **Stack:** Java 25 LTS (`--release 25`), Spring Boot `4.2.0`, `decision-core`, `spring-boot-starter-webmvc`, `spring-boot-starter-validation`, `spring-boot-starter-kafka`, `spring-boot-starter-actuator`, `springdoc-openapi-starter-webmvc-ui`, Jackson 3 (`tools.jackson.*`).
  - **Restrição arquitetural rígida:** **zero dependência de `spring-boot-starter-data-mongodb`** — o runtime nunca acessa o banco do Control Plane (`RN-008`).
- **Arquitetura Hexagonal (`com.plataformadecisao.runtime.evaluation`):**
  - `domain/model`:
    - `RuntimeIdentity` (`EngineKey configuredEngineKey`, `String instanceId`, `Instant startedAt`) — valida `ENGINE_KEY` no startup (*fail fast* via `EngineKey` se ausente ou inválido).
    - `ActiveRuleSnapshot` (`EngineKey engineKey`, `int versionNumber`, `EngineContract contract`, `RuleDefinition ruleDefinition`, `String checksumSha256`, `Instant publishedAt`, `Instant loadedAt`).
    - `RuntimeEvaluationOutcome` (`EngineKey engineKey`, `int ruleVersion`, `boolean matched`, `boolean fallbackApplied`, `String appliedRuleId`, `Map<String, Object> output`, `double evaluationTimeMs`, `String instanceId`).
  - `domain/exception`: `EngineSnapshotNotLoadedException` (`ENGINE_NOT_READY`), `SnapshotIntegrityException`.
  - `domain/port/in`: `EvaluateDecisionUseCase`, `ApplyPublishedSnapshotUseCase`, `GetRuntimeStateUseCase`.
  - `domain/port/out`:
    - `ActiveSnapshotStorePort` (mantém o snapshot corrente em memória de forma *thread-safe*).
    - `BootstrapSnapshotClientPort` (busca inicial da última versão publicada no Control Plane).
    - `SnapshotActivatedHookPort` (gancho limpo de extensão com implementação *no-op* padrão na `US-005`, substituído na `US-006` para disparar heartbeat imediato após hot-reload).
  - `application/service`:
    - `RuntimeEvaluationService`: lê atomicamente `ActiveSnapshotStorePort.current()`, lança `EngineSnapshotNotLoadedException` se vazio, valida `input` via `InputPayloadValidator` (`decision-core`) e avalia via `RuleEvaluator` (`decision-core`).
    - `SnapshotLifecycleService`: garante `RN-007` descartando qualquer snapshot cujo `engineKey != runtimeIdentity.configuredEngineKey()`; verifica `checksumSha256` com `RuleSnapshotChecksum`; garante monotonicidade descartando `incoming.versionNumber <= current.versionNumber`; grava atomicamente no `ActiveSnapshotStorePort` e notifica `SnapshotActivatedHookPort`.
  - `adapter/out/memory`: `InMemoryAtomicSnapshotStore` baseado em `AtomicReference<ActiveRuleSnapshot>` (*lock-free* nas leituras de avaliação) + cache LRU (`1.000` entradas) de `eventId`s processados.
  - `adapter/out/http`: `ControlPlaneRestClientAdapter` usando `RestClient` (Spring 7) chamando `GET {CONTROL_PLANE_URL}/api/v1/engines/{ENGINE_KEY}/versions/latest` (trata `404` como motor ainda sem versão publicada sem falhar o startup).
  - `adapter/in/web`: `EvaluationController`, `EvaluationWebMapper`, `RuntimeExceptionHandler` (`ProblemDetail`), `CorrelationIdFilter`.
  - `adapter/in/messaging`: `RulePublishedKafkaListener` (`@KafkaListener` em `plataforma-decisao.rules.published.v1`).
  - `config`: `RuntimeStartupBootstrap` (executa carga inicial ao receber `ConsumerPartitionsAssignedEvent` e mantém retentativa em background com backoff caso o Control Plane esteja temporariamente indisponível no boot — `CA-01`, `RN-008`), `RuntimeHealthIndicator` (expõe `engineKey`, `instanceId`, `snapshotLoaded` e `activeVersion` em `/actuator/health`).
- **Infraestrutura Multi-Container Local (`Produtos/plataforma-decisao/infra/local/`):**
  - `apps/backend/engine-runtime/Dockerfile` (multi-stage build com Java 25 JRE).
  - `Produtos/plataforma-decisao/infra/local/docker-compose.runtimes.yml` definindo como exemplo funcional (`CA-04`): 2 containers para `elegibilidade-credito` (`:8081`, `:8082`) e 1 container para `alerta-fraude` (`:8083`) conectados à `dev-local-net`.

---

### 2.2 Contratos REST (OpenAPI)
**Porta padrão:** `${SERVER_PORT:8081}` (parametrizável por instância). **Headers padrão:** `Content-Type: application/json` e propagação de `X-Correlation-Id`.

| Método e Rota | Request DTO | Response (`2xx`) | Erros (`ProblemDetail`) | Idempotência |
| :--- | :--- | :--- | :--- | :--- |
| `POST /api/v1/evaluate` | `EvaluateRequest` | `200 OK` (`EvaluateResponse`) | `400`, `422`, `503` | Sim (avaliação determinística pura em memória) |
| `GET /api/v1/runtime/info` | `—` | `200 OK` (`RuntimeInfoResponse`) | `—` | Sim (diagnóstico local e health operacional) |

#### Exemplo `POST /api/v1/evaluate` (`EvaluateRequest`)
```json
{
  "input": {
    "idade": 28,
    "rendaMensal": 6500.00,
    "scoreCredito": 810
  }
}
```

#### Exemplo Response `200 OK` (`EvaluateResponse`)
```json
{
  "engineKey": "elegibilidade-credito",
  "ruleVersion": 3,
  "matched": true,
  "fallbackApplied": false,
  "appliedRuleId": "regra-vip-score-alto",
  "output": {
    "aprovado": true,
    "limiteSugerido": 15000.00,
    "motivo": "APROVADO_SCORE_ALTO"
  },
  "evaluationTimeMs": 0.84,
  "instanceId": "elegibilidade-credito-01"
}
```

#### Exemplo `GET /api/v1/runtime/info` (`RuntimeInfoResponse`)
```json
{
  "engineKey": "elegibilidade-credito",
  "instanceId": "elegibilidade-credito-01",
  "snapshotLoaded": true,
  "activeVersion": 3,
  "checksumSha256": "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
  "loadedAt": "2026-11-20T19:01:02Z",
  "startedAt": "2026-11-20T19:00:55Z"
}
```
*(Quando ainda não existir versão publicada no startup, `snapshotLoaded = false`, `activeVersion = null`, `checksumSha256 = null`, `loadedAt = null`, mantendo `/actuator/health` como `UP` — `CA-01`.)*

#### Mapeamento de Erros (`ProblemDetail` — RFC 9457)
| Status | `code` | Cenário |
| :--- | :--- | :--- |
| `400 Bad Request` | `VALIDATION_ERROR` | JSON malformado ou objeto `input` ausente/nulo |
| `422 Unprocessable Entity` | `INVALID_EVALUATION_INPUT` | Campo obrigatório do contrato ausente ou tipo incompatível com `contractSnapshot` |
| `503 Service Unavailable` | `ENGINE_NOT_READY` | Container saudável porém ainda sem nenhuma versão publicada carregada em memória |

---

### 2.3 Mensageria Kafka (KRaft)
- **Tópicos produzidos:** N/A na `US-005` *(heartbeat é introduzido na `US-006`)*.
- **Tópico consumido:** `plataforma-decisao.rules.published.v1`
- **Partition Key (na origem):** `engineKey` (`RN-007` — eventos do mesmo motor chegam ordenados por versão).
- **Consumer Group ID (Fan-Out Obrigatório — ADR-0002):** `plataforma-decisao.engine-runtime.${ENGINE_KEY}.${INSTANCE_ID}` com `auto-offset-reset: latest` — garante que **todas** as `1..N` réplicas de um motor recebam todos os eventos de publicação em modo broadcast.
- **Filtro e Idempotência sem MongoDB:**
  1. Se `event.payload.engineKey != ENGINE_KEY`: descarta imediatamente em `O(1)` (`RN-007`).
  2. Se `eventId` já está no cache LRU em memória (`1.000` últimas entradas) **ou** `payload.versionNumber <= currentSnapshot.versionNumber`: descarta de forma idempotente sem substituir a versão mais recente.
  3. Valida `checksumSha256` via `RuleSnapshotChecksum` antes de trocar o `AtomicReference`.
- **Estratégia de Retry / DLT:**
  - Configura `DefaultErrorHandler` com `ExponentialBackOffWithMaxRetries(3)` (`1s`, multiplicador `2.0`) + `DeadLetterPublishingRecoverer` direcionando para `plataforma-decisao.rules.published.v1-dlt`.
  - Exceções permanentes (`DeserializationException`, `InvalidEngineKeyException`, `InvalidEngineContractException`, `InvalidRuleDefinitionException`, `SnapshotIntegrityException`) são configuradas como *not-retryable* e encaminhadas imediatamente à DLT com log estruturado (`correlationId`, `eventId`, `engineKey`, `instanceId`).

---

### 2.4 Modelagem MongoDB
- **Coleções impactadas:** **Nenhuma.** O módulo `engine-runtime` não possui conexão nem dependência MongoDB (`ADR-0001`, `RN-008`). Todo o estado de snapshot ativo reside exclusivamente em memória (`AtomicReference<ActiveRuleSnapshot>`).

---

### 2.5 Impacto Frontend Angular 22+
- **Impacto UI:** N/A na `US-005` *(história exclusivamente de backend Execution Plane; a visualização de instâncias e versões ativas no Portal é escopo da `US-006`)*.

---

### 2.6 Requisitos Não Funcionais (Segurança, Performance, Observabilidade)
- **Configuração por Ambiente (Fail-Fast):**
  - `ENGINE_KEY` (**obrigatória** — validada com `new EngineKey(engineKey)` na inicialização; aplicação aborta startup se ausente ou inválida).
  - `INSTANCE_ID` (opcional — padrão `${ENGINE_KEY}-${randomShortUuid}` ou hostname do container).
  - `CONTROL_PLANE_URL` (padrão `http://localhost:8080`).
  - `KAFKA_BOOTSTRAP_SERVERS` (padrão `localhost:9092`).
  - `SERVER_PORT` (padrão `8081`).
- **Performance & Concorrência:** Virtual Threads habilitadas (`spring.threads.virtual.enabled=true`); caminho crítico `POST /api/v1/evaluate` 100% *lock-free* sobre `AtomicReference.get()` sem chamadas de rede ou banco; meta de latência p95 `< 10 ms` em avaliação em memória; limite máximo de payload `64 KB`.
- **Observabilidade (Logs/Métricas/Tracing):**
  - `CorrelationIdFilter` propagando `X-Correlation-Id` no MDC;
  - Métricas Micrometer: `plataforma_decisao_evaluations_total{engineKey,matched,fallbackApplied}`, `plataforma_decisao_evaluation_duration_seconds{engineKey}` e gauge `plataforma_decisao_active_rule_version{engineKey,instanceId}`;
  - Logs SLF4J registram apenas `engineKey`, `instanceId`, `ruleVersion`, `matched`, `appliedRuleId`, `evaluationTimeMs` e `correlationId` — **proibido logar valores de `input` ou `output` (LGPD)**.

---

### 2.7 Decomposição em Tarefas Técnicas
- [ ] **T1 — Scaffold `engine-runtime` & Domínio/Aplicação:** adicionar módulo `engine-runtime` no `apps/backend/pom.xml` (Java 25, Spring Boot 4.2.0, sem MongoDB), implementar `RuntimeIdentity`, `ActiveRuleSnapshot`, `InMemoryAtomicSnapshotStore`, `RuntimeEvaluationService`, `SnapshotLifecycleService` e `SnapshotActivatedHookPort`.
- [ ] **T2 — Adapters Kafka Consumer & Bootstrap HTTP:** implementar `ControlPlaneRestClientAdapter` (`RestClient`), `RuntimeStartupBootstrap` (disparo via `ConsumerPartitionsAssignedEvent` + retry em background) e `RulePublishedKafkaListener` (`group.id` por `ENGINE_KEY + INSTANCE_ID`, idempotência monotônica + LRU, `DefaultErrorHandler` + `-dlt`).
- [ ] **T3 — Camada Web REST & Config:** implementar `EvaluationController` (`POST /api/v1/evaluate`, `GET /api/v1/runtime/info`), `RuntimeExceptionHandler` (`ProblemDetail` incluindo `503 ENGINE_NOT_READY`), `CorrelationIdFilter`, `RuntimeHealthIndicator`, `application.yml` / `application-local.yml`.
- [ ] **T4 — Empacotamento & Compose Multi-Instância:** criar `engine-runtime/Dockerfile` e `Produtos/plataforma-decisao/infra/local/docker-compose.runtimes.yml` com 2 réplicas para `elegibilidade-credito` (`:8081`, `:8082`) e 1 para `alerta-fraude` (`:8083`).
- [ ] **T5 — Qualidade Completa:** cenários BDD na Camada 3 (DoR), unitários JUnit 6 + AssertJ + Mockito + PITest (`>= 80%`) cobrindo `RN-007`, `RN-008`, `RN-009` e monotonicidade, mais `*IT.java` com `KafkaContainer("apache/kafka:4.2.2")` + `Awaitility` validando hot-reload, fan-out, idempotência e envio à DLT.
- [ ] **T6 — Documentação & Sync do Cofre:** atualizar OpenAPI/AsyncAPI em `docs/`, READMEs (`apps/backend/README.md`, `Produtos/plataforma-decisao/README.md`), runbook de execução multi-container, `CHANGELOG.md` e Camada 4 da `US-005`.

---

## Camada 3 — Qualidade e Casos de Teste BDD (`garantir-qualidade`)
*(Pendente)*

---

## Camada 4 — Registro de Entrega e Sincronização (`escrever-documentacao`)
*(Pendente)*
