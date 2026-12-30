---
tipo: documentacao-capacidade
camada: docs-produto
projeto: plataforma-decisao
status: ativo
atualizado_em: 2026-12-30
epicos: [EP-002, EP-003, EP-008, EP-010]
historias: [US-005, US-013, US-025, US-031]
regras_negocio: [RN-001, RN-007, RN-008, RN-015, RN-026]
adrs: [ADR-0001, ADR-0002, ADR-0004, ADR-0008, ADR-0012]
tags: [funcionalidades, execution-plane, engine-runtime, kie-engine-runtime, decision-gateway, kafka, streaming]
---

# 4. Execução Distribuída, Gateway Central e Streaming Assíncrono

---

## 1. Visão Geral e Escopo da Capacidade

Define como os sistemas consumidores invocam decisões em produção com **isolamento real de falhas**, **baixa latência em memória**, **autonomia *offline*** e flexibilidade de integração: **REST direto aos runtimes**, **REST centralizado via `decision-gateway` (`:8088`)** ou **streaming assíncrono via Apache Kafka**.

- **Personas atendidas:** Sistemas Consumidores (Originação, Checkout, Antifraude) e Engenheiro de Plataforma / SRE (`PER-02`).
- **Módulos envolvidos:** `engine-runtime` (`:8081+`), `kie-engine-runtime` (`:8081+` / `:8091..8093`) e `decision-gateway` (`:8088`).

---

## 2. Fluxo Arquitetural

```mermaid
flowchart LR
    C["Sistemas Consumidores"] -->|"REST via Gateway"| GW["decision-gateway (:8088)<br/>(CB + Rate Limit · Stateless)"]
    C -->|"REST Direto"| ER["engine-runtime (:8081+)<br/>(NATIVE · Zero MongoDB)"]
    C -->|"REST Direto"| KR["kie-engine-runtime (:8091+)<br/>(DMN · Zero MongoDB)"]
    GW -->|"Proxy HTTP Resiliente"| ER
    GW -->|"Proxy HTTP Resiliente"| KR
    C <-->|"decisions.input.v1 /<br/>decisions.evaluated.v1"| K["Apache Kafka 4.2.2 KRaft"]
    K <-->|"Competing Consumers<br/>(async-eval.*)"| ER
    K <-->|"Competing Consumers<br/>(async-eval.*)"| KR
    K -->|"Fan-out Hot-Reload<br/>(rules / kie.rules)"| ER
    K -->|"Fan-out Hot-Reload<br/>(rules / kie.rules)"| KR
```

---

## 3. Detalhamento das Funcionalidades

### 3.1 Runtimes Isolados, Avaliação Lock-Free e Autonomia Offline (`US-005`, `US-013`, `RN-007`, `RN-008`, `RN-015`)

Cada instância de execução é um microsserviço *stateless* parametrizado por `ENGINE_KEY` e `INSTANCE_ID` que processa exclusivamente o seu próprio motor.

- **Zero dependência de banco:** nem `engine-runtime` nem `kie-engine-runtime` possuem drivers ou dependências MongoDB.
- **Execução *lock-free* em memória:** snapshots ativos são mantidos em `AtomicReference` (`InMemoryAtomicSnapshotStore` / `InMemoryAtomicKieSnapshotStore`) com virtual threads habilitadas (`spring.threads.virtual.enabled=true`).
- **Endpoint síncrono `POST /api/v1/evaluate`:**
  - Corpo limitado a **`65.536` bytes (`64 KB`)** (`PayloadSizeLimitFilter` validando `Content-Length` e streaming *chunked*).
  - Antes do carregamento da primeira versão publicada, responde **`503 ENGINE_NOT_READY`** mantendo `/actuator/health` operacional (`liveness`).
  - Retorna `decisionId` (UUID), `variant` (`CHAMPION`/`CHALLENGER`), `evaluationTimeMs`, `instanceId`, `appliedModels[]` e `enrichmentWarnings[]`.
- **Inspeção operacional `GET /api/v1/runtime/info`:** informa `engineKey`, `engineType`, `instanceId`, `snapshotLoaded`, `activeVersion`, `checksumSha256`, `executionsLastMinute`, `nodeName`, `podNamespace`, `loadedAt`, `startedAt` e (em DMN) `modelNamespace`, `modelName`, `decisionCount` e `compilationTimeMs`.
- **Autonomia *offline* (`RN-008`):** após a carga inicial do snapshot, quedas do Control Plane, MongoDB ou Kafka **não interrompem** a avaliação síncrona. Por LGPD, `input`, `output` e XML `.dmn` nunca são gravados em logs.

### 3.2 Bootstrap HTTP, Hot-Reload Fan-Out Kafka e DLTs (`US-005`, `US-013`, `US-030`)

Garante que novas réplicas subam já atualizadas e que todas as réplicas em execução recebam cada nova versão publicada sem reiniciar pods.

- **Bootstrap HTTP desacoplado (`RuntimeStartupBootstrap` / `KieRuntimeStartupBootstrap`):** consulta `GET /api/v1/{engines|kie-engines}/{engineKey}/versions/latest` após subir o consumer Kafka. Se o Control Plane estiver offline, agenda retentativa assíncrona (`APP_BOOTSTRAP_RETRY_BACKOFF_MS=5000`).
- **Fan-out real por instância:** cada pod assina o tópico de publicação com `group.id` exclusivo **`<prefix>.<ENGINE_KEY>.<INSTANCE_ID>`**, garantindo que **100% das réplicas** recebam cada evento sem competir por partições.
- **Regras estritas de ativação (em ordem):**
  1. **Isolamento (`RN-007`, `RN-031`):** descarta eventos de outro `engineKey` ou `tenantId` (fallback `"default"` para envelopes legados).
  2. **Deduplicação em memória:** ignora `eventId` já processado no cache **LRU de `1.000` chaves**.
  3. **Integridade criptográfica:** recalcula SHA-256 canônico (`RuleSnapshotChecksum` ou `DmnSnapshotChecksum`); divergência preserva o snapshot ativo e encaminha para DLT.
  4. **Segurança e pré-compilação DMN (`RN-014`, `RN-015`):** valida `<= 512 KB`, anti-XXE e compila o `DMNRuntime` fora do caminho síncrono antes da troca.
  5. **CAS estritamente monotônico:** só aplica se `candidate.versionNumber > activeVersion`.
- **DLT sem explosão de tópicos:** `DefaultErrorHandler` com backoff exponencial (`1000ms`, `x2.0`, `3` tentativas) e `DeadLetterPublishingRecoverer` enviando falhas permanentes imediatamente para `rules.published.v1-dlt` ou `kie.rules.published.v1-dlt`.

### 3.3 Decision Gateway Central Stateless (`:8088`) (`US-025`, `ADR-0008`, `RN-026`)

Ponto HTTP único opcional para consumidores que não desejam gerenciar as URLs individuais de cada motor, sem desabilitar o acesso direto aos containers.

- **Arquitetura enxuta:** **zero MongoDB, zero Kafka e zero `kie-dmn-core`**. Reutiliza apenas `EngineKey`, `SimpleCircuitBreaker` e `SimpleRateLimiter` de `decision-core`.
- **Roteamento composto (`RouteResolverPort`):**
  1. **Mapa estático:** `app.gateway.static-routes` (ideal para ambientes locais, Compose e demo).
  2. **Descoberta DNS Kubernetes:** quando `GATEWAY_K8S_DNS_ENABLED=true`, resolve automaticamente `http://<engineKey>-runtime.<namespace>.svc.cluster.local:8081` (`NATIVE`) e `<engineKey>-kie-runtime` (`APACHE_KIE_DMN`).
- **Proteção contra *noisy neighbor* por `(engineType, engineKey)`:**
  - *Circuit breaker* isolado (`GATEWAY_CB_FAILURE_THRESHOLD=5`, `OPEN` `15s`, `HALF_OPEN` `2` chamadas) → **`503 CIRCUIT_OPEN`**.
  - *Rate limiter* por motor (`GATEWAY_RATE_LIMIT_RPS=200`) → **`429 RATE_LIMITED`**.
  - Timeout configurável (`GATEWAY_TIMEOUT_MS=3000`) → **`504 GATEWAY_TIMEOUT`** / erro de IO → **`502 UPSTREAM_BAD_GATEWAY`**.
  - Limite de payload `65.536` bytes (`413 PAYLOAD_TOO_LARGE`) e `Redirect.NEVER`.
- **Proxy fiel e rastreável:** preserva status, `Content-Type` e corpo do runtime, propagando `X-Correlation-Id` e adicionando `X-Gateway-Target-Engine: <engineType>:<engineKey>`.
- **Observabilidade:** `GET /api/v1/gateway/routes` (estado do circuit breaker sem expor segredos), `/actuator/health/{liveness,readiness}` e métricas Prometheus `plataforma_decisao_gateway_*`.

### 3.4 Avaliação Assíncrona em Streaming via Kafka (`US-025`, `US-031`, `ADR-0008`, `RN-026`)

Habilita processamento desacoplado de alto volume sobre os mesmos runtimes isolados, reaproveitando todo o pipeline (enriquecimento, ML, experimentos, auditoria LGPD e contador de `60s`).

- **Ativação explícita:** `autoStartup` controlado por `APP_ASYNC_EVALUATION_ENABLED` (padrão `false`).
- **Escalabilidade horizontal (*Competing Consumers*):** diferentemente do *fan-out* de regras, o consumo assíncrono usa grupo compartilhado **`plataforma-decisao.async-eval.<engineType>.<engineKey>`** com paralelismo ajustável via **`app.async-evaluation.concurrency`** (`APP_ASYNC_EVALUATION_CONCURRENCY`, padrão `1`).
- **Segurança e idempotência:**
  - Filtra estritamente por `(engineType, engineKey)` (`RN-007`).
  - Deduplica `eventId` via `BoundedTtlCache` (**`10.000` entradas / `10` minutos**).
  - Valida o `replyTopic` solicitado contra allowlist explícita (`APP_ASYNC_ALLOWED_REPLY_TOPICS`, padrão `plataforma-decisao.decisions.evaluated.v1`).
- **Correlação na demo de carga (`US-031`):** o cenário local [demo-4-motores](../../demo-4-motores/README.md) utiliza `5` partições de entrada, `5` de resposta e `concurrency=5` por motor assíncrono, medindo latência ponta a ponta até a decisão correlacionada por `requestId` e `correlationId`.

---

## 4. Referência Técnica Consolidada

### 4.1 Endpoints REST

| Serviço | Método e Rota | Descrição |
| :--- | :--- | :--- |
| `engine-runtime` / `kie-engine-runtime` | `POST /api/v1/evaluate` | Avaliação síncrona *lock-free* (`<= 64 KB`) |
| `engine-runtime` / `kie-engine-runtime` | `GET /api/v1/runtime/info` | Estado da réplica, snapshot ativo e `executionsLastMinute` |
| `decision-gateway` (`:8088`) | `POST /api/v1/gateway/evaluate/{engineType}/{engineKey}` | Proxy resiliente para o runtime correspondente |
| `decision-gateway` (`:8088`) | `GET /api/v1/gateway/routes` | Rotas estáticas registradas e estado do *circuit breaker* |
| Todos os 3 módulos | `GET /actuator/health/{liveness,readiness}` · `/prometheus` | Probes Kubernetes independentes e métricas Micrometer |

### 4.2 Tópicos Kafka e Principais Variáveis

- **Tópicos:** `rules.published.v1` (+ `-dlt`), `kie.rules.published.v1` (+ `-dlt`), `decisions.input.v1`, `decisions.evaluated.v1`.
- **Variáveis de runtime:** `ENGINE_KEY`, `INSTANCE_ID`, `SERVER_PORT`, `CONTROL_PLANE_URL`, `KAFKA_BOOTSTRAP_SERVERS`, `APP_BOOTSTRAP_ENABLED`, `APP_BOOTSTRAP_RETRY_BACKOFF_MS`, `APP_ASYNC_EVALUATION_ENABLED`, `APP_ASYNC_EVALUATION_CONCURRENCY`, `APP_ASYNC_ALLOWED_REPLY_TOPICS`.
- **Variáveis do Gateway:** `SERVER_PORT` (`8088`), `GATEWAY_TIMEOUT_MS` (`3000`), `GATEWAY_CB_FAILURE_THRESHOLD` (`5`), `GATEWAY_CB_OPEN_SECONDS` (`15`), `GATEWAY_CB_HALF_OPEN_CALLS` (`2`), `GATEWAY_RATE_LIMIT_RPS` (`200`), `GATEWAY_K8S_DNS_ENABLED` (`false`), `GATEWAY_K8S_NAMESPACE`, `GATEWAY_K8S_SERVICE_SUFFIX` (`-runtime`), `GATEWAY_K8S_KIE_SERVICE_SUFFIX` (`-kie-runtime`), `GATEWAY_K8S_SERVICE_PORT` (`8081`).

### 4.3 Principais Erros (`ProblemDetail` — RFC 9457)

| Serviço | Status | `code` | Gatilho |
| :--- | :--- | :--- | :--- |
| Runtimes | `400` / `422` | `VALIDATION_ERROR` / `INVALID_EVALUATION_INPUT` | Payload `> 64 KB`, JSON malformado ou violação de contrato nativo |
| Runtimes | `503` | `ENGINE_NOT_READY` / `ENRICHMENT_UNAVAILABLE` / `ML_MODEL_NOT_READY` | Snapshot, conector `FAIL_CLOSED` ou modelo ML `failClosed` indisponível |
| Gateway | `400` / `404` / `413` | `INVALID_REQUEST` / `GATEWAY_ROUTE_NOT_FOUND` / `PAYLOAD_TOO_LARGE` | Tipo/chave inválidos, rota ausente ou corpo `> 64 KB` |
| Gateway | `429` / `502` / `503` / `504` | `RATE_LIMITED` / `UPSTREAM_BAD_GATEWAY` / `CIRCUIT_OPEN` / `GATEWAY_TIMEOUT` | Limite de taxa, erro de IO, circuito aberto ou timeout |

---

## 5. Rastreabilidade e Navegação

- **Contratos completos:** [contratos-rest-engine-runtime.md](../contratos-rest-engine-runtime.md), [contratos-rest-kie-engine-runtime.md](../contratos-rest-kie-engine-runtime.md) e [contratos-rest-decision-gateway.md](../contratos-rest-decision-gateway.md)
- **ADRs:** [ADR-0001](../../contexto/adrs/ADR-0001-arquitetura-multimodulo-control-execution-plane.md), [ADR-0002](../../contexto/adrs/ADR-0002-modelo-regras-outbox-fanout-runtime.md), [ADR-0008](../../contexto/adrs/ADR-0008-gateway-central-e-avaliacao-assincrona-kafka.md)
- **Histórias:** [US-005](../../historias/concluidas/US-005-executar-motor-isolado-avaliacao-rest.md), [US-013](../../historias/concluidas/US-013-executar-motor-isolado-apache-kie-runtime.md), [US-025](../../historias/concluidas/US-025-execucao-assincrona-kafka-e-gateway-central-roteamento.md), [US-031](../../historias/concluidas/US-031-correlacao-kafka.md)
- **Demo de carga:** [demo-4-motores/README.md](../../demo-4-motores/README.md)
- **Navegação:** [← 3. Simulação, Qualidade Preventiva & IA](./03-simulacao-qualidade-preventiva-e-ia.md) · [README principal](../../README.md) · [Próxima: 5. Decision Intelligence Híbrida & Experimentação →](./05-decision-intelligence-hibrida-e-experimentacao.md)
