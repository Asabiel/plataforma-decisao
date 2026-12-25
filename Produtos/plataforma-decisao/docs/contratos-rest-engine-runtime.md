---
tipo: referencia-contrato-rest
camada: docs-produto
projeto: plataforma-decisao
status: ativo
atualizado_em: 2026-12-25
tags: [rest, openapi, kafka, engine-runtime, hot-reload, dlt, problem-detail, docker-compose]
---

# Referência de Contratos REST, Kafka e Runbook — Engine Runtime (`:8081+`)

Documentação de referência (quadrante **Referência — Diátaxis**) e guia operacional dos contratos HTTP/REST, consumidor Kafka fan-out e empacotamento multi-instância do módulo `engine-runtime` (`Produtos/plataforma-decisao/apps/backend/engine-runtime`).

- **Base URL local padrão:** `http://localhost:8081` (configurável por `SERVER_PORT`)
- **OpenAPI 3.1 JSON:** `http://localhost:8081/v3/api-docs`
- **Swagger UI:** `http://localhost:8081/swagger-ui.html`
- **Healthcheck & Probes Actuator:** `http://localhost:8081/actuator/health`, `/actuator/health/liveness` (`livenessState`) e `/actuator/health/readiness` (`readinessState,snapshotReadiness` — controlado por `APP_READINESS_REQUIRE_SNAPSHOT`). `server.shutdown: graceful` (`SHUTDOWN_TIMEOUT=30s`).
- **Métricas Prometheus:** `http://localhost:8081/actuator/prometheus`
- **Cabeçalho de Correlação:** `X-Correlation-Id` (aceito na entrada ou gerado em UUID pelo `CorrelationIdFilter`, propagado no MDC, no cabeçalho de resposta e nas respostas `ProblemDetail`).

---

## 1. Arquitetura de Inicialização, Hot-Reload e Avaliação Síncrona

```mermaid
sequenceDiagram
    participant CP as "Control Plane (:8080)"
    participant K as "Apache Kafka 4.2.2<br/>(rules.published.v1)"
    participant ER as "Engine Runtime (:8081)<br/>ENGINE_KEY configurável"
    participant Store as "InMemoryAtomicSnapshotStore<br/>(AtomicReference + LRU 1000)"
    participant Client as "Sistema Consumidor"

    ER->>K: Assina tópico com groupId = prefix.ENGINE_KEY.INSTANCE_ID
    ER->>CP: GET /api/v1/engines/{ENGINE_KEY}/versions/latest (bootstrap HTTP)
    alt Snapshot publicado existe (200 OK)
        CP-->>ER: RuleSnapshotResponse (vN + checksumSha256)
        ER->>Store: Valida SHA-256 + troca atômica monotônica
    else Nenhuma publicação (404) ou CP offline
        ER-->>ER: Permanece saudável (UP); agenda retry se CP offline
    end

    Client->>ER: POST /api/v1/evaluate { input }
    alt Snapshot carregado em memória
        ER->>Store: Leitura lock-free + DecisionTableEvaluator (decision-core)
        ER-->>Client: 200 OK (ruleVersion, matched, fallbackApplied, output, evaluationTimeMs, instanceId)
    else Sem snapshot carregado
        ER-->>Client: 503 Service Unavailable (ENGINE_NOT_READY)
    end

    CP->>K: Publica RulePublishedEventEnvelope (key = engineKey)
    K-->>ER: Entrega fan-out para todas as réplicas
    alt engineKey == ENGINE_KEY, eventId inédito, SHA-256 válido, version > ativa
        ER->>Store: Hot-reload atômico zero-downtime + aciona SnapshotActivatedHookPort
    else Outro ENGINE_KEY ou duplicado/obsoleto
        ER-->>ER: Descarta idempotentemente (RN-007)
    else JSON inválido ou checksum corrompido
        ER->>K: DefaultErrorHandler -> plataforma-decisao.rules.published.v1-dlt
    end
```

> **Isolamento e autonomia (`RN-007`, `RN-008`):** o módulo `engine-runtime` **não** possui dependência de MongoDB. Após carregar a versão ativa em memória via bootstrap ou Kafka, continua respondendo `POST /api/v1/evaluate` com latência submilissegundo mesmo com o Control Plane completamente fora do ar. Por conformidade LGPD, payloads de `input` e `output` **nunca** são gravados em logs.

---

## 2. Variáveis de Ambiente

| Variável | Obrigatória | Padrão | Descrição |
| :--- | :--- | :--- | :--- |
| `ENGINE_KEY` | **Sim** (no perfil padrão) | `""` (`elegibilidade-credito` no perfil `local`) | Identificador `kebab-case` (`3..64` caracteres, `RN-001`) do motor executado por esta instância; validado no startup com *fail-fast*. |
| `INSTANCE_ID` | Não | `<ENGINE_KEY>-<uuid8>` | Identificador único da réplica (até `120` caracteres), usado em logs, `/runtime/info`, `/actuator/health` e composição do `group.id` Kafka. |
| `SERVER_PORT` | Não | `8081` | Porta HTTP do servidor embutido. |
| `CONTROL_PLANE_URL` | Não | `http://localhost:8080` | URL base do Control Plane para bootstrap inicial via `GET /versions/latest`. |
| `CONTROL_PLANE_CONNECT_TIMEOUT_MS` | Não | `2000` | Timeout de conexão HTTP do bootstrap. |
| `CONTROL_PLANE_READ_TIMEOUT_MS` | Não | `3000` | Timeout de leitura HTTP do bootstrap. |
| `APP_BOOTSTRAP_ENABLED` | Não | `true` | Habilita/desabilita a busca HTTP inicial em `/versions/latest`. |
| `APP_BOOTSTRAP_RETRY_BACKOFF_MS` | Não | `5000` | Intervalo de retentativa em segundo plano caso o Control Plane esteja indisponível no startup. |
| `KAFKA_BOOTSTRAP_SERVERS` | Não | `localhost:9092` | Endereço(s) do cluster Apache Kafka 4.x. |
| `APP_KAFKA_TOPICS_RULES_PUBLISHED` | Não | `plataforma-decisao.rules.published.v1` | Tópico de entrada para hot-reload de regras publicadas. |
| `APP_KAFKA_TOPICS_RULES_PUBLISHED_DLT` | Não | `plataforma-decisao.rules.published.v1-dlt` | Dead Letter Topic para envelopes malformados ou com SHA-256 inválido. |
| `APP_KAFKA_TOPICS_RUNTIME_HEARTBEAT` | Não | `plataforma-decisao.runtime.heartbeat.v1` | Tópico de saída para emissão periódica/imediata de heartbeats (`US-006`). |
| `APP_KAFKA_CONSUMER_GROUP_PREFIX` | Não | `plataforma-decisao.engine-runtime` | Prefixo do `group.id` fan-out (`<prefix>.<ENGINE_KEY>.<INSTANCE_ID>`). |
| `HEARTBEAT_ENABLED` | Não | `true` | Habilita/desabilita o agendador periódico de heartbeat. |
| `HEARTBEAT_INITIAL_DELAY_MS` | Não | `1000` | Atraso inicial (ms) antes do primeiro heartbeat periódico. |
| `HEARTBEAT_INTERVAL_MS` | Não | `10000` | Intervalo fixo (ms) entre emissões periódicas de heartbeat. |
| `HEARTBEAT_SEND_TIMEOUT_MS` | Não | `2000` | Timeout (ms) ao enviar o registro de heartbeat ao broker Kafka. |

---

## 3. Endpoints REST

### 3.1 `POST /api/v1/evaluate`

Avalia o objeto `input` contra o snapshot publicado ativo em memória. Limite máximo do corpo da requisição: `65.536` bytes (`64 KB`).

**Request (`application/json`):**
```json
{
  "input": {
    "score": 760,
    "rendaMensal": 5200.50
  },
  "routingKey": "cliente-123"
}
```
> `routingKey` é opcional e utilizado para split determinístico `Champion/Challenger` (`RN-023`, SHA-256 `% 100`).

**Response `200 OK` (`EvaluateResponse`):**
```json
{
  "engineKey": "elegibilidade-credito",
  "ruleVersion": 3,
  "matched": true,
  "fallbackApplied": false,
  "appliedRuleId": "regra-vip",
  "output": {
    "aprovado": true,
    "limiteAprovado": 15000.00
  },
  "evaluationTimeMs": 0.312,
  "instanceId": "credito-1",
  "decisionId": "f47ac10b-58cc-4372-a567-0e02b2c3d479",
  "variant": "CHAMPION"
}
```
> Campos aditivos Onda 2 (`EP-007`): `decisionId` (UUID único da avaliação para consulta na auditoria `/api/v1/audit/decisions/{decisionId}`) e `variant` (`CHAMPION` | `CHALLENGER`).

### 3.1.1 Tópicos Kafka Aditivos (Onda 2 — `EP-007`)
- **Consumo:** `${APP_KAFKA_TOPICS_EXPERIMENTS_POLICY:plataforma-decisao.experiments.policy.v1}` (ativa/atualiza/limpa o slot dual-snapshot `ActiveExperimentSlot` sem bloquear avaliações).
- **Produção assíncrona:** `${APP_KAFKA_TOPICS_EXPERIMENTS_SHADOW:plataforma-decisao.experiments.shadow.v1}` (pool limitado `APP_EXPERIMENT_SHADOW_QUEUE_CAPACITY=2048`) e `${APP_KAFKA_TOPICS_DECISIONS_AUDIT:plataforma-decisao.decisions.audit.v1}` (fila `APP_AUDIT_QUEUE_CAPACITY=4096` com mascaramento LGPD pré-emissão via `APP_AUDIT_MASKING_SALT`).

### 3.1.2 Extensões Aditivas da Onda 3 (`EP-008` — `US-025` e `US-027`)
- **`EvaluateResponse`:** inclui campo aditivo `enrichmentWarnings: string[]` (ex.: `["bureau-score:fallback_applied"]` quando `FAIL_OPEN_DEFAULT` é acionado).
- **Novo erro `503 Service Unavailable` (`ENRICHMENT_UNAVAILABLE`):** retornado quando conector com `FAIL_CLOSED` falha ou está com *circuit breaker* aberto (`RN-028`).
- **Avaliação assíncrona via Kafka (`APP_ASYNC_EVALUATION_ENABLED=false|true`):** consome `plataforma-decisao.decisions.input.v1` em grupo compartilhado `plataforma-decisao.async-eval.NATIVE.<engineKey>`, deduplica por `eventId` (`10.000` / `10` min), valida `replyTopic` contra `APP_ASYNC_ALLOWED_REPLY_TOPICS` e publica resultado em `plataforma-decisao.decisions.evaluated.v1`.
- **Enriquecimento pré-avaliação:** consome `plataforma-decisao.connectors.updated.v1` (`APP_ENRICHMENT_CONSUMER_AUTO_STARTUP=false|true`) com cache TTL bounded, `SimpleCircuitBreaker`, DNS anti-SSRF, `Redirect.NEVER` e segredo lido exclusivamente via `System.getenv(secretEnvVarName)`.

> **Sem correspondência (`RN-009`):** quando nenhuma regra condicional nem fallback for satisfeita, retorna `200 OK` com `matched = false`, `appliedRuleId = null` e `output` igual ao `defaultOutput` da tabela de decisão.

### 3.2 `GET /api/v1/runtime/info`

Retorna o estado operacional atual do snapshot carregado em memória na instância.

**Response `200 OK` (`RuntimeInfoResponse`):**
```json
{
  "engineKey": "elegibilidade-credito",
  "instanceId": "credito-1",
  "snapshotLoaded": true,
  "activeVersion": 3,
  "checksumSha256": "7186b6ae83462d3c75ea9a91c591d690368cf8db2e8cce0060d86a147abf9ea2",
  "loadedAt": "2026-11-21T17:34:45.250947Z",
  "startedAt": "2026-11-21T17:34:06.294519Z",
  "executionsLastMinute": 42,
  "nodeName": "k8s-node-1",
  "podNamespace": "plataforma-decisao-prod"
}
```

Antes da primeira publicação, `snapshotLoaded` retorna `false` e `activeVersion`, `checksumSha256` e `loadedAt` retornam `null`.

### 3.3 `GET /actuator/health`, `/liveness` e `/readiness`

- `runtime` (`RuntimeHealthIndicator`): mantém detalhes operacionais (`engineKey`, `instanceId`, `snapshotLoaded`, `activeVersion`).
- `liveness` (`livenessState`): independente de dependências externas (`RN-008`, `RN-018`).
- `readiness` (`readinessState,snapshotReadiness`): retorna `503 OUT_OF_SERVICE` antes do bootstrap concluir ou quando `APP_READINESS_REQUIRE_SNAPSHOT=true` e não há snapshot carregado; `200 UP` caso contrário (`RN-018`). Quando `APP_BOOTSTRAP_ENABLED=false`, considera o bootstrap concluído.

**Identidade Downward API (`US-017`):** `INSTANCE_ID` (fallback `POD_NAME` -> `HOSTNAME`), `POD_IP`, `NODE_NAME` e `POD_NAMESPACE`. No `@PreDestroy`, emite heartbeat `lifecycleState=SHUTDOWN` (timeout curto, falha apenas em `WARN`).

---

## 4. Catálogo de Erros HTTP (`ProblemDetail` — RFC 9457)

Respostas de erro utilizam `Content-Type: application/problem+json` com `type`, `title`, `status`, `detail`, `instance`, `code`, `correlationId`, `timestamp` e `errors`.

| Status HTTP | `code` | Gatilho |
| :--- | :--- | :--- |
| `400 Bad Request` | `VALIDATION_ERROR` | Corpo JSON ausente/malformado, campo `input` ausente/nulo ou payload superior a `65.536` bytes (`64 KB`). |
| `422 Unprocessable Entity` | `INVALID_EVALUATION_INPUT` | `input` viola o `EngineContract` ativo (campo obrigatório ausente ou tipo incompatível com `FieldType`, com lista `errors[{field, message}]`). |
| `503 Service Unavailable` | `ENGINE_NOT_READY` | A instância está saudável (`UP`), porém ainda não carregou nenhum snapshot publicado ativo em memória. |
| `503 Service Unavailable` | `ML_MODEL_NOT_READY` | Modelo ML obrigatório (`failClosed=true`) ausente ou com `checksumSha256` divergente no cache em memória (`RN-029`). |
| `500 Internal Server Error` | `INTERNAL_ERROR` | Falha interna inesperada na avaliação. |

### 4.1 Extensões Onda 4 (`EP-009` — Execução Híbrida ML & Multi-Tenancy)
- **Ordem determinística de execução:** `1. Enriquecimento (US-027) -> 2. Modelos ML pré-executados ONNX (US-028) -> 3. Tabela de Decisão`.
- **`EvaluateResponse`:** inclui campo aditivo `appliedModels[]` (`modelKey`, `modelVersion`, `format`, `latencyMs`, `fallbackUsed`).
- **Tópico ML consumido (opcional via `autoStartup`):** `plataforma-decisao.ml.models.published.v1`.
- **Multi-tenancy (`US-030`):** heartbeat inclui `tenantId` (default `"default"`) e `RulePublishedKafkaListener` filtra eventos por `(tenantId, engineKey)` mantendo retrocompatibilidade com envelopes legados sem `tenantId`.

---

## 5. Contrato do Consumidor Kafka Fan-Out e DLT

- **Tópico consumido:** `${APP_KAFKA_TOPICS_RULES_PUBLISHED:plataforma-decisao.rules.published.v1}`
- **Fan-out (`ADR-0002`):** cada réplica gera `group.id = <prefix>.<ENGINE_KEY>.<INSTANCE_ID>` (ex.: `plataforma-decisao.engine-runtime.elegibilidade-credito.credito-1`), recebendo todas as publicações sem competir por partições.
- **Regras de aplicação:**
  1. Se `payload.engineKey != ENGINE_KEY`: descarta como `IGNORED_OTHER_ENGINE` (`RN-007`).
  2. Se `eventId` já constar no cache LRU (`1.000` últimas chaves em `InMemoryAtomicSnapshotStore`): descarta como `IGNORED_DUPLICATE_EVENT`.
  3. Calcula `RuleSnapshotChecksum.computeSha256(contract, table)` (com `DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS`); se divergir de `checksumSha256`, lança `SnapshotIntegrityException` mantendo a versão ativa intacta.
  4. Executa CAS estritamente monotônico em `AtomicReference` (`candidate.versionNumber() > current.versionNumber()`); versões menores ou iguais são ignoradas como `IGNORED_STALE_VERSION`.
- **Resiliência e DLT (`KafkaRuntimeConfig`):** `DefaultErrorHandler` com `DeadLetterPublishingRecoverer` direcionado para `plataforma-decisao.rules.published.v1-dlt`, `ExponentialBackOff` (`1000ms`, `x2.0`, `3` tentativas) e roteamento imediato (sem retry) para exceções permanentes (`SnapshotDeserializationException`, `SnapshotIntegrityException`, `InvalidEngineKeyException`, `InvalidEngineContractException`, `InvalidRuleDefinitionException`, `IllegalArgumentException`, `DeserializationException`).

### 5.1 Produtor Kafka de Heartbeat (`US-006`)

- **Tópico produzido:** `${APP_KAFKA_TOPICS_RUNTIME_HEARTBEAT:plataforma-decisao.runtime.heartbeat.v1}`
- **Partition Key:** `engineKey + ":" + instanceId` (`RuntimeHeartbeat.partitionKey()`).
- **Disparos:** agendamento periódico (`HeartbeatScheduler` via `fixedDelayString = ${HEARTBEAT_INTERVAL_MS:10000}`) e disparo imediato pós hot-reload via `ImmediateHeartbeatOnReloadHook` acoplado ao `SnapshotActivatedHookPort`.
- **Autonomia (`RN-008`):** falhas transitórias ao publicar no Kafka são capturadas e registradas apenas em `WARN` pelo `HeartbeatEmissionService`, sem jamais interromper o atendimento de `POST /api/v1/evaluate`.

---

## 6. Métricas Micrometer / Prometheus

- `plataforma_decisao_active_rule_version` (Gauge, tags `engineKey`, `instanceId`): versão ativa em memória (`0` quando ainda não carregada).
- `plataforma_decisao_evaluations_total` (Counter, tags `engineKey`, `matched`, `fallbackApplied`): contador de avaliações síncronas.
- `plataforma_decisao_evaluation_duration_seconds` (Timer, tag `engineKey`): latência das avaliações síncronas em memória.

---

## 7. Runbook — Execução Multi-Instância com Docker Compose

O arquivo [Produtos/plataforma-decisao/infra/local/docker-compose.runtimes.yml](../infra/local/docker-compose.runtimes.yml) empacota o `engine-runtime/Dockerfile` e sobe **3 instâncias isoladas** conectadas à rede Docker `local_dev-local-net` (criada por `infra/local/docker-compose.yml`):

| Serviço / Container | Porta Host | `ENGINE_KEY` | `INSTANCE_ID` |
| :--- | :--- | :--- | :--- |
| `runtime-elegibilidade-credito-1` (`pd-runtime-credito-1`) | `:8081` | `elegibilidade-credito` | `credito-1` |
| `runtime-elegibilidade-credito-2` (`pd-runtime-credito-2`) | `:8082` | `elegibilidade-credito` | `credito-2` |
| `runtime-alerta-fraude-1` (`pd-runtime-fraude-1`) | `:8083` | `alerta-fraude` | `fraude-1` |

```powershell
# 1. Garantir infraestrutura base (MongoDB 8 + Kafka 4.2.2) ativa
docker compose -f infra/local/docker-compose.yml up -d

# 2. Subir Control Plane (:8080) no host para bootstrap /versions/latest (opcional antes de publicar)
#    (Containers acessam o host via http://host.docker.internal:8080 e Kafka via kafka:29092)

# 3. Construir e iniciar as 3 instâncias isoladas
docker compose -f Produtos/plataforma-decisao/infra/local/docker-compose.runtimes.yml up -d --build

# 4. Consultar estado das réplicas e avaliar em paralelo
Invoke-RestMethod http://localhost:8081/api/v1/runtime/info
Invoke-RestMethod http://localhost:8082/api/v1/runtime/info
Invoke-RestMethod http://localhost:8083/api/v1/runtime/info

# 5. Encerrar as instâncias isoladas ao finalizar
docker compose -f Produtos/plataforma-decisao/infra/local/docker-compose.runtimes.yml down
```
