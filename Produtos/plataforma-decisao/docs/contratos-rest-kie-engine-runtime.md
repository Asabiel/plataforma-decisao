---
tipo: referencia-contrato-rest
camada: docs-produto
projeto: plataforma-decisao
status: ativo
atualizado_em: 2026-12-25
tags: [rest, openapi, kafka, kie-engine-runtime, apache-kie, dmn, hot-reload, dlt, problem-detail, prometheus]
---

# Referência de Contratos REST, Kafka e Operação — KIE Engine Runtime (`:8081+`)

Documentação de referência (quadrante **Referência — Diátaxis**) dos contratos HTTP/REST, consumidor Kafka fan-out, pipeline de segurança/pré-compilação DMN e observabilidade do módulo isolado `kie-engine-runtime` (`Produtos/plataforma-decisao/apps/backend/kie-engine-runtime`).

- **Base URL local padrão:** `http://localhost:8081` (configurável por `SERVER_PORT`; portas `:8091+` reservadas para Compose multi-instância na `US-014`)
- **OpenAPI 3.1 JSON:** `http://localhost:8081/v3/api-docs`
- **Swagger UI:** `http://localhost:8081/swagger-ui.html`
- **Healthcheck & Probes Actuator:** `http://localhost:8081/actuator/health`, `/actuator/health/liveness` (`livenessState`) e `/actuator/health/readiness` (`readinessState,snapshotReadiness` — controlado por `APP_READINESS_REQUIRE_SNAPSHOT`). `server.shutdown: graceful` (`SHUTDOWN_TIMEOUT=30s`).
- **Métricas Prometheus:** `http://localhost:8081/actuator/prometheus`
- **Cabeçalho de Correlação:** `X-Correlation-Id` (aceito na entrada até `64` caracteres ou gerado em UUID pelo `CorrelationIdFilter`, propagado no MDC, no cabeçalho de resposta e nas respostas `ProblemDetail`).

---

## 1. Arquitetura de Pré-Compilação, Hot-Reload e Avaliação Síncrona

```mermaid
sequenceDiagram
    participant CP as "Control Plane (:8080)"
    participant K as "Apache Kafka 4.2.2<br/>(kie.rules.published.v1)"
    participant KR as "KIE Engine Runtime<br/>ENGINE_KEY configurável"
    participant Comp as "KieDmnCompilerAdapter<br/>(anti-XXE + 512 KB + kie-dmn-core)"
    participant Store as "InMemoryAtomicKieSnapshotStore<br/>(AtomicReference + LRU 1000)"
    participant Client as "Sistema Consumidor"

    KR->>K: Assina tópico com groupId = prefix.ENGINE_KEY.INSTANCE_ID
    KR->>CP: GET /api/v1/kie-engines/{ENGINE_KEY}/versions/latest (bootstrap HTTP)
    alt Snapshot DMN publicado existe (200 OK)
        CP-->>KR: KieDmnSnapshotResponse (vN + dmnXml + checksumSha256)
        KR->>Comp: Verifica SHA-256, anti-XXE, <= 512 KB e pré-compila DMNRuntime
        Comp-->>KR: CompiledKieHandle (compilationTimeMs registrado)
        KR->>Store: Troca atômica monotônica lock-free
    else Nenhuma publicação (404) ou CP offline
        KR-->>KR: Permanece saudável (UP); agenda retry em background se CP offline
    end

    Client->>KR: POST /api/v1/evaluate { input, decisionNames }
    alt Snapshot pré-compilado ativo
        KR->>Store: Leitura lock-free (ZERO parsing XML, ZERO recompilação)
        KR-->>Client: 200 OK (engineType=APACHE_KIE_DMN, ruleVersion, outputs, decisions, messages, evaluationTimeMs)
    else Sem snapshot carregado
        KR-->>Client: 503 Service Unavailable (ENGINE_NOT_READY)
    end

    CP->>K: Publica KieDmnPublishedEventEnvelope (key = engineKey)
    K-->>KR: Entrega fan-out para todas as réplicas
    alt engineKey == ENGINE_KEY, eventId inédito, SHA-256 válido, version > ativa
        KR->>Comp: Pré-compila fora do caminho síncrono (RN-015)
        KR->>Store: Hot-reload atômico zero-downtime + aciona KieSnapshotActivatedHookPort
    else Outro ENGINE_KEY, duplicado ou versão obsoleta
        KR-->>KR: Descarta idempotentemente (RN-007)
    else JSON inválido, SHA-256 divergente, XXE, > 512 KB ou FEEL inválido
        KR->>K: DefaultErrorHandler -> plataforma-decisao.kie.rules.published.v1-dlt
    end
```

> **Isolamento e autonomia (`RN-007`, `RN-008`, `RN-014`, `RN-015`):** o módulo `kie-engine-runtime` possui **zero dependências MongoDB**. Toda validação XML/XXE e compilação `DMNRuntime` ocorre exclusivamente no bootstrap HTTP ou no consumidor Kafka — jamais em requisições `POST /api/v1/evaluate`. Após a carga inicial, a avaliação continua retornando `200 OK` mesmo com o Control Plane offline. Por conformidade LGPD, `input`, `outputs` e o XML `.dmn` **nunca** são gravados em logs.

---

## 2. Variáveis de Ambiente

| Variável | Obrigatória | Padrão | Descrição |
| :--- | :--- | :--- | :--- |
| `ENGINE_KEY` | **Sim** (fail-fast `RN-001`) | `""` (`credito-scorecard-dmn` no perfil `local`) | Chave `kebab-case` (`3..64` caracteres) do motor DMN executado por esta instância. |
| `INSTANCE_ID` | Não | `<ENGINE_KEY>-<uuid8>` | Identificador único da réplica (até `120` caracteres), usado em logs, `/runtime/info`, `/actuator/health` e `group.id` Kafka. |
| `SERVER_PORT` | Não | `8081` | Porta HTTP interna do servidor. |
| `CONTROL_PLANE_URL` | Não | `http://localhost:8080` | Base URL do Control Plane para bootstrap HTTP (`/api/v1/kie-engines/{engineKey}/versions/latest`). |
| `CONTROL_PLANE_CONNECT_TIMEOUT_MS` | Não | `2000` | Timeout de conexão HTTP (ms) no bootstrap. |
| `CONTROL_PLANE_READ_TIMEOUT_MS` | Não | `3000` | Timeout de leitura HTTP (ms) no bootstrap. |
| `APP_BOOTSTRAP_ENABLED` | Não | `true` | Habilita/desabilita busca HTTP inicial em `/versions/latest`. |
| `APP_BOOTSTRAP_RETRY_BACKOFF_MS` | Não | `5000` | Intervalo de retentativa (ms) em segundo plano se o Control Plane estiver offline no startup. |
| `KAFKA_BOOTSTRAP_SERVERS` | Não | `localhost:9092` | Endereço(s) do cluster Apache Kafka 4.x KRaft. |
| `APP_KAFKA_TOPICS_KIE_RULES_PUBLISHED` | Não | `plataforma-decisao.kie.rules.published.v1` | Tópico dedicado de snapshots DMN publicados. |
| `APP_KAFKA_TOPICS_KIE_RULES_PUBLISHED_DLT` | Não | `plataforma-decisao.kie.rules.published.v1-dlt` | Dead Letter Topic para envelopes malformados, SHA-256 inválido, XXE ou DMN não compilável. |
| `APP_KAFKA_TOPICS_RUNTIME_HEARTBEAT` | Não | `plataforma-decisao.runtime.heartbeat.v1` | Tópico de saída para emissão periódica e pós-reload de heartbeats `APACHE_KIE_DMN` (`US-014`). |
| `HEARTBEAT_ENABLED` | Não | `true` | Habilita/desabilita agendamento periódico de heartbeat (`KieHeartbeatScheduler`). |
| `HEARTBEAT_INITIAL_DELAY_MS` | Não | `1000` | Atraso inicial (ms) do primeiro heartbeat periódico. |
| `HEARTBEAT_INTERVAL_MS` | Não | `10000` | Intervalo (ms) entre heartbeats periódicos. |
| `HEARTBEAT_SEND_TIMEOUT_MS` | Não | `2000` | Timeout (ms) ao publicar heartbeat no broker Kafka. |
| `APP_KAFKA_CONSUMER_AUTO_STARTUP` | Não | `true` | Controla início automático do listener Kafka. |
| `APP_KAFKA_CONSUMER_GROUP_PREFIX` | Não | `plataforma-decisao.kie-engine-runtime` | Prefixo do `group.id` fan-out (`<prefix>.<ENGINE_KEY>.<INSTANCE_ID>`). |
| `APP_KAFKA_CONSUMER_RETRY_INITIAL_MS` | Não | `1000` | Intervalo inicial do backoff exponencial do consumer Kafka. |
| `APP_KAFKA_CONSUMER_RETRY_MULTIPLIER` | Não | `2.0` | Fator multiplicador do backoff exponencial. |
| `APP_KAFKA_CONSUMER_RETRY_MAX_ATTEMPTS` | Não | `3` | Número máximo de tentativas para falhas transientes antes de encaminhar à DLT. |

---

## 3. Endpoints REST

### 3.1 `POST /api/v1/evaluate`

Avalia o mapa `input` contra o modelo DMN pré-compilado ativo em memória. Limite máximo do corpo da requisição: **`65.536` bytes (`64 KB`)**, verificado em `PayloadSizeLimitFilter` tanto por `Content-Length` quanto por leitura limitada do stream (`Transfer-Encoding: chunked`).

**Request (`application/json`):**
```json
{
  "input": {
    "idade": 30,
    "renda": 7500.00,
    "dataReferencia": "2026-12-21"
  },
  "decisionNames": [],
  "routingKey": "cliente-123"
}
```
> Se `decisionNames` for omitido ou vazio, todas as decisões do DRD são avaliadas (`evaluateAll`). `routingKey` é opcional para split determinístico `Champion/Challenger` (`RN-023`).

**Response `200 OK` (`EvaluateKieDmnResponse`):**
```json
{
  "engineKey": "credito-scorecard-dmn",
  "engineType": "APACHE_KIE_DMN",
  "ruleVersion": 2,
  "instanceId": "kie-credito-1",
  "modelNamespace": "https://plataforma-decisao.local/dmn/credito-scorecard-dmn",
  "modelName": "CreditoDrdScorecard",
  "hasErrors": false,
  "evaluationTimeMs": 0.482,
  "outputs": {
    "PontuacaoParcial": 750,
    "DecisaoFinal": "APROVADO",
    "DataCalculada": "2026-12-21"
  },
  "decisions": [
    { "decisionId": "_dec_score", "decisionName": "PontuacaoParcial", "status": "SUCCEEDED", "result": 750, "messages": [] },
    { "decisionId": "_dec_final", "decisionName": "DecisaoFinal", "status": "SUCCEEDED", "result": "APROVADO", "messages": [] },
    { "decisionId": "_dec_data", "decisionName": "DataCalculada", "status": "SUCCEEDED", "result": "2026-12-21", "messages": [] }
  ],
  "messages": [],
  "decisionId": "f47ac10b-58cc-4372-a567-0e02b2c3d479",
  "variant": "CHAMPION"
}
```
> Campos aditivos Onda 2 (`EP-007`): `decisionId` (UUID único para trilha de auditoria `/api/v1/audit/decisions/{decisionId}`) e `variant` (`CHAMPION` | `CHALLENGER`).

### 3.1.1 Tópicos Kafka Aditivos (Onda 2 — `EP-007`)
- **Consumo:** `${APP_KAFKA_TOPICS_EXPERIMENTS_POLICY:plataforma-decisao.experiments.policy.v1}` (pré-compila e ativa `ActiveKieExperimentSlot` fora do caminho síncrono `RN-015`).
- **Produção assíncrona:** `${APP_KAFKA_TOPICS_EXPERIMENTS_SHADOW:plataforma-decisao.experiments.shadow.v1}` (pool limitado `APP_EXPERIMENT_SHADOW_QUEUE_CAPACITY=2048`) e `${APP_KAFKA_TOPICS_DECISIONS_AUDIT:plataforma-decisao.decisions.audit.v1}` (fila `APP_AUDIT_QUEUE_CAPACITY=4096` com mascaramento LGPD pré-emissão via `APP_AUDIT_MASKING_SALT`).

### 3.1.2 Extensões Aditivas da Onda 3 (`EP-008` — `US-025` e `US-027`)
- **`EvaluateKieDmnResponse`:** inclui campo aditivo `enrichmentWarnings: string[]`.
- **Novo erro `503 Service Unavailable` (`ENRICHMENT_UNAVAILABLE`):** retornado quando conector com `FAIL_CLOSED` falha ou está com *circuit breaker* aberto (`RN-028`).
- **Avaliação assíncrona via Kafka (`APP_ASYNC_EVALUATION_ENABLED=false|true`):** consome `plataforma-decisao.decisions.input.v1` em grupo compartilhado `plataforma-decisao.async-eval.APACHE_KIE_DMN.<engineKey>`, deduplica por `eventId` (`10.000` / `10` min), valida `replyTopic` contra `APP_ASYNC_ALLOWED_REPLY_TOPICS` e publica resultado em `plataforma-decisao.decisions.evaluated.v1`.
- **Enriquecimento pré-avaliação:** consome `plataforma-decisao.connectors.updated.v1` (`APP_ENRICHMENT_CONSUMER_AUTO_STARTUP=false|true`) com cache TTL bounded, `SimpleCircuitBreaker`, DNS anti-SSRF, `Redirect.NEVER` e segredo lido exclusivamente via `System.getenv(secretEnvVarName)`.

### 3.2 `GET /api/v1/runtime/info`

Retorna o estado operacional e os metadados do modelo DMN pré-compilado ativo.

**Response `200 OK` (`KieRuntimeInfoResponse`):**
```json
{
  "engineKey": "credito-scorecard-dmn",
  "engineType": "APACHE_KIE_DMN",
  "instanceId": "kie-credito-1",
  "snapshotLoaded": true,
  "activeVersion": 2,
  "checksumSha256": "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
  "modelNamespace": "https://plataforma-decisao.local/dmn/credito-scorecard-dmn",
  "modelName": "CreditoDrdScorecard",
  "decisionCount": 3,
  "compilationTimeMs": 142.35,
  "loadedAt": "2026-12-21T14:00:05Z",
  "startedAt": "2026-12-21T14:00:01Z",
  "executionsLastMinute": 128,
  "nodeName": "k8s-node-dmn-1",
  "podNamespace": "plataforma-decisao-prod"
}
```
Antes da primeira publicação, `snapshotLoaded` é `false` e os campos do snapshot (`activeVersion`, `checksumSha256`, `modelNamespace`, `modelName`, `decisionCount`, `compilationTimeMs`, `loadedAt`) são `null`.

### 3.3 `GET /actuator/health`, `/liveness` e `/readiness`

- `kieRuntime` (`KieRuntimeHealthIndicator`): expõe `engineKey`, `engineType`, `instanceId`, `snapshotLoaded`, `activeVersion`, `modelName` e `compilationTimeMs`.
- `liveness` (`livenessState`): isolada de Kafka/Control Plane (`RN-008`, `RN-018`).
- `readiness` (`readinessState,snapshotReadiness`): retorna `503 OUT_OF_SERVICE` antes do bootstrap concluir ou quando `APP_READINESS_REQUIRE_SNAPSHOT=true` sem snapshot compilado; `200 UP` caso contrário (`RN-018`). Quando `APP_BOOTSTRAP_ENABLED=false`, considera o bootstrap concluído.

**Identidade Downward API (`US-017`):** `INSTANCE_ID` (fallback `POD_NAME` -> `HOSTNAME`), `POD_IP` (IP padronizado), `NODE_NAME` e `POD_NAMESPACE`. No `@PreDestroy`, emite heartbeat `lifecycleState=SHUTDOWN` (`WARN` se broker indisponível).

---

## 4. Catálogo de Erros HTTP (`ProblemDetail` — RFC 9457)

Respostas de erro usam `Content-Type: application/problem+json` com `type`, `title`, `status`, `detail`, `instance`, `code`, `correlationId`, `timestamp` e `errors`.

| Status HTTP | `code` | Gatilho |
| :--- | :--- | :--- |
| `400 Bad Request` | `VALIDATION_ERROR` | JSON ausente/malformado, campo `input` ausente/nulo ou corpo excedendo `65.536` bytes (`64 KB`). |
| `503 Service Unavailable` | `ENGINE_NOT_READY` | Instância saudável (`UP`), mas ainda sem snapshot DMN válido pré-compilado em memória. |
| `503 Service Unavailable` | `ML_MODEL_NOT_READY` | Modelo ML obrigatório (`failClosed=true`) ausente ou com `checksumSha256` divergente no cache em memória (`RN-029`). |
| `500 Internal Server Error` | `INTERNAL_ERROR` | Falha interna inesperada durante a avaliação DMN. |

### 4.1 Extensões Onda 4 (`EP-009` — Execução Híbrida PMML/ONNX & Multi-Tenancy)
- **Ordem determinística de execução:** `1. Enriquecimento (US-027) -> 2. Modelos ML pré-executados PMML/ONNX (US-028) -> 3. Avaliação DMN`.
- **`EvaluateKieDmnResponse`:** inclui campo aditivo `appliedModels[]` (`modelKey`, `modelVersion`, `format`, `latencyMs`, `fallbackUsed`).
- **Tópico ML consumido (opcional via `autoStartup`):** `plataforma-decisao.ml.models.published.v1`.
- **Multi-tenancy (`US-030`):** heartbeat inclui `tenantId` (default `"default"`) e `KieRulePublishedKafkaListener` filtra eventos por `(tenantId, engineKey)` mantendo retrocompatibilidade com envelopes legados sem `tenantId`.

---

## 5. Contrato do Consumidor Kafka Fan-Out e DLT

- **Tópico consumido:** `${APP_KAFKA_TOPICS_KIE_RULES_PUBLISHED:plataforma-decisao.kie.rules.published.v1}`
- **Fan-out (`ADR-0002`):** cada réplica gera `group.id = <prefix>.<ENGINE_KEY>.<INSTANCE_ID>` (ex.: `plataforma-decisao.kie-engine-runtime.credito-scorecard-dmn.kie-credito-1`).
- **Pipeline de ativação (`KieSnapshotLifecycleService`):**
  1. Valida `payload.engineKey == ENGINE_KEY` (`RN-007`); caso contrário descarta como `IGNORED_OTHER_ENGINE`.
  2. Verifica `eventId` no cache LRU (`1.000` últimas chaves em `InMemoryAtomicKieSnapshotStore`); se repetido, descarta como `IGNORED_DUPLICATE_EVENT`.
  3. Pré-valida monotonicidade (`candidate.versionNumber > activeVersion`); versões `<=` são descartadas como `IGNORED_STALE_VERSION` antes da compilação.
  4. Recalcula `DmnSnapshotChecksum.computeSha256(dmnXml)`; divergência lança `KieSnapshotIntegrityException`.
  5. Executa validação UTF-8 `<= 524.288` bytes (`512 KB`), proteção anti-XXE (`<!DOCTYPE`, `<!ENTITY`, JAXP endurecido) e pré-compilação `DMNRuntimeBuilder` (`RN-014`, `RN-015`).
  6. Efetua troca atômica CAS monotônica (`AtomicReference`) e dispara `KieSnapshotActivatedHookPort` (`ImmediateKieHeartbeatOnReloadHook`, emitindo heartbeat imediato `APACHE_KIE_DMN` na `US-014`).
- **Produtor de Heartbeat (`US-014`, `RN-016`):** publica no tópico `plataforma-decisao.runtime.heartbeat.v1` com chave de partição `APACHE_KIE_DMN:<ENGINE_KEY>:<INSTANCE_ID>`, `engineType: "APACHE_KIE_DMN"` e `compilationTimeMs`. Falhas transitórias do broker são capturadas em `WARN` (`RN-008`) sem degradar `POST /api/v1/evaluate`.
- **Resiliência e DLT (`KafkaKieRuntimeConfig`):** `DefaultErrorHandler` com `DeadLetterPublishingRecoverer` para `plataforma-decisao.kie.rules.published.v1-dlt`, backoff exponencial e encaminhamento **imediato** (sem retry) para `DeserializationException`, `KieSnapshotDeserializationException`, `KieSnapshotIntegrityException`, `KieSnapshotSecurityException`, `KieSnapshotCompilationException`, `InvalidEngineKeyException` e `IllegalArgumentException`.

---

## 6. Métricas Micrometer / Prometheus

Expostas em `GET /actuator/prometheus`:

- `plataforma_decisao_kie_active_rule_version` (Gauge, tags `engineKey`, `instanceId`): versão DMN ativa pré-compilada (`0` quando ausente).
- `plataforma_decisao_kie_evaluations_total` (Counter, tags `engineKey`, `hasErrors`): total de avaliações síncronas.
- `plataforma_decisao_kie_evaluation_duration_seconds` (Timer, tag `engineKey`): latência de avaliação em memória (sem compilação).
- `plataforma_decisao_kie_compilation_duration_seconds` (Timer, tag `engineKey`): tempo de pré-compilação no bootstrap/*hot-reload*.
- `plataforma_decisao_kie_reloads_total` (Counter, tags `engineKey`, `outcome`): contagem por desfecho (`APPLIED`, `IGNORED_OTHER_ENGINE`, `IGNORED_DUPLICATE_EVENT`, `IGNORED_STALE_VERSION`).

---

## 7. Build Docker e Execução Local (PowerShell com JDK 25)

```powershell
# Build da imagem container não-root (a partir de Produtos/plataforma-decisao/apps/backend)
docker build -f kie-engine-runtime/Dockerfile -t pd-kie-engine-runtime:local .

# Multi-instância Docker Compose (:8091, :8092 credito-scorecard-dmn + :8093 elegibilidade-seguro-dmn)
docker compose -f Produtos/plataforma-decisao/infra/local/docker-compose.kie-runtimes.yml up -d --build

# Execução local via Maven (perfil local, JDK 25)
$env:JAVA_HOME = 'C:\Program Files\Java\jdk-25'
$env:Path = "$env:JAVA_HOME\bin;$env:Path"
$env:ENGINE_KEY = 'credito-scorecard-dmn'
$env:SERVER_PORT = '8091'
.\mvnw.cmd -pl kie-engine-runtime spring-boot:run "-Dspring-boot.run.profiles=local"
```
