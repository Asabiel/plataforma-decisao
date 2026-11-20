---
id: US-006
epico: EP-002
titulo: "Registrar heartbeat das instâncias isoladas e visualizar topologia no portal"
status: backlog
prioridade: media
regras_negocio: [RN-010]
adrs: [ADR-0001, ADR-0002]
atualizado_em: 2026-11-20
tags: [historia, execution-plane, control-plane, heartbeat, observabilidade]
---

# US-006 — Registrar heartbeat das instâncias isoladas e visualizar topologia no portal

> **História Evolutiva em 4 Camadas:** Consulte [quality-gates.md](../../../../vault/04-qualidade/quality-gates.md) para validar DoR e DoD.

---

## Camada 1 — Visão de Negócio (`criar-historia-negocio`)

### 1.1 Contexto e Valor de Negócio
Quando vários containers isolados estão rodando para diferentes motores, o time precisa de visibilidade centralizada no Portal Único para saber quantas réplicas estão vivas em cada motor e se alguma ficou com versão defasada.

### 1.2 Narrativa da História
- **Como** Engenheiro de Plataforma / SRE (`PER-02`)
- **Quero** que cada container de motor envie periodicamente seu heartbeat (com `engineKey`, `instanceId`, `activeVersion`) e o Portal exiba a topologia consolidada
- **Para que** eu identifique rapidamente instâncias `ONLINE`, `OFFLINE` ou `DEFASADA` em um único painel.

### 1.3 Regras de Negócio Vinculadas
*(Registradas em [regras-negocio.md](../../contexto/regras-negocio.md))*
- `RN-010`: Instância é `ONLINE` dentro da janela de heartbeat, `OFFLINE` após expiração, e sinalizada como `DEFASADA` se `activeVersion` divergir da última versão publicada do motor.

### 1.4 Critérios de Aceite de Negócio
- `CA-01`: Cada container em execução emite heartbeat periódico via Kafka contendo `engineKey`, `instanceId`, `activeVersion`, `startedAt` e `timestamp`.
- `CA-02`: O Control Plane processa os heartbeats e expõe a lista de instâncias agrupadas por motor.
- `CA-03`: O Portal Angular exibe um painel de Topologia mostrando por motor: total de instâncias online, versão ativa de cada container e alerta visual caso alguma instância esteja `DEFASADA` ou `OFFLINE`.

### 1.5 Escopo, Fora de Escopo e Dependências
- **Inclui:** Emissão de heartbeat no runtime, consumo no Control Plane e tela de Topologia no Angular.
- **Não inclui (fora de escopo desta fatia):** Métricas detalhadas de latência p99 ou auto-scaling automático de containers.
- **Dependências:** `US-005` (runtime isolado em execução).

---

## Camada 2 — Refinamento Técnico / Engenharia de Software (`refinar-historia-tecnica`)

### 2.1 Análise de Impacto Arquitetural
- **Decisões Arquiteturais / ADRs:** [ADR-0001](../../contexto/adrs/ADR-0001-arquitetura-multimodulo-control-execution-plane.md) e [ADR-0002](../../contexto/adrs/ADR-0002-modelo-regras-outbox-fanout-runtime.md) (topologia reativa em tempo de leitura, upsert monotônico em `runtime_instances`, índice TTL 24h e disparo imediato pós hot-reload).
- **Módulo `engine-runtime` (`com.plataformadecisao.runtime.heartbeat`):**
  - `domain/model`: `RuntimeHeartbeat` (`engineKey`, `instanceId`, `activeVersion` nullable, `startedAt`, `timestamp`, `hostAddress`).
  - `domain/port/in`: `EmitHeartbeatUseCase`.
  - `domain/port/out`: `HeartbeatPublisherPort`.
  - `application/service`: `HeartbeatEmissionService` (lê snapshot corrente via `ActiveSnapshotStorePort` da `US-005` e publica o heartbeat).
  - `adapter/out/messaging`: `KafkaHeartbeatPublisherAdapter` (`KafkaTemplate` no tópico `plataforma-decisao.runtime.heartbeat.v1`).
  - `config`:
    - `HeartbeatScheduler`: `@Scheduled(fixedDelayString = "${app.heartbeat.interval-ms:10000}")` emitindo heartbeat contínuo (falhas transitórias no Kafka são apenas logadas em `WARN` sem interromper a avaliação REST — `RN-008`).
    - `ImmediateHeartbeatOnReloadHook`: implementa `SnapshotActivatedHookPort` (`US-005`) para emitir heartbeat imediato logo após ativação de nova versão, convergindo a visão no Portal em `< 1s`.
- **Módulo `control-plane` (novo bounded context `com.plataformadecisao.controlplane.topology`):**
  - `domain/model`:
    - `RuntimeInstanceRecord` (`id`, `engineKey`, `instanceId`, `activeVersion` nullable, `startedAt`, `lastHeartbeatAt`, `hostAddress`).
    - `ConnectivityStatus` (`enum`): `ONLINE`, `OFFLINE`.
    - `VersionSyncStatus` (`enum`): `SYNCHRONIZED`, `OUT_OF_SYNC` *(sinalizada na UI como `DEFASADA`)*, `NO_PUBLISHED_VERSION`.
    - `InstanceTopologyView` (`instanceId`, `engineKey`, `activeVersion`, `connectivityStatus`, `syncStatus`, `outdated`, `startedAt`, `lastHeartbeatAt`, `hostAddress`).
    - `EngineTopologySummary` (`engineKey`, `engineName`, `registered`, `latestPublishedVersion`, `onlineCount`, `offlineCount`, `outOfSyncCount`, `instances`).
    - `TopologySnapshot` (`evaluatedAt`, `heartbeatTimeoutSeconds`, `totalEngines`, `totalOnlineInstances`, `totalOfflineInstances`, `totalOutOfSyncInstances`, `engines`).
  - `domain/service`: `TopologyStatusCalculator` (serviço de domínio puro recebendo `Clock` e `Duration heartbeatTimeout` para avaliar `RN-010`: `ONLINE` quando `!lastHeartbeatAt.isBefore(now.minus(heartbeatTimeout))`, `OFFLINE` caso contrário; `OUT_OF_SYNC` quando `latestPublishedVersion != null && !Objects.equals(activeVersion, latestPublishedVersion)`).
  - `domain/port/in`: `RecordHeartbeatUseCase`, `GetTopologyUseCase`, `ListEngineInstancesUseCase`.
  - `domain/port/out`: `RuntimeInstanceRepositoryPort`, `EngineCatalogPort` (lê `DecisionEngine` existentes em `engines`).
  - `application/service`: `TopologyQueryService`, `HeartbeatIngestionService`.
  - `adapter/in/messaging`: `RuntimeHeartbeatKafkaListener` (`@KafkaListener` + `@RetryableTopic`).
  - `adapter/out/persistence`: `RuntimeInstanceDocument`, `MongoRuntimeInstanceRepositoryAdapter` (upsert atômico com filtro monotônico `lastHeartbeatAt <= incoming.timestamp`).
  - `adapter/in/web`: `TopologyController`.
- **Módulo Frontend (`Produtos/plataforma-decisao/apps/frontend/src/app/features/topology/`):**
  - Painel global de topologia (`/topology`) e visualização contextual de instâncias dentro do detalhe do motor (`/engines/:engineKey`).

---

### 2.2 Contratos REST (OpenAPI)
**Headers padrão:** `Content-Type: application/json` e propagação de `X-Correlation-Id`.

| Método e Rota | Request DTO | Response (`2xx`) | Erros (`ProblemDetail`) | Idempotência |
| :--- | :--- | :--- | :--- | :--- |
| `GET /api/v1/topology?engineKey=&status=&syncStatus=` | `—` | `200 OK` (`TopologyResponse`) | `400`, `422` | Sim (leitura) |
| `GET /api/v1/engines/{engineKey}/instances` | `—` | `200 OK` (`EngineTopologyResponse`) | `404`, `422` | Sim (leitura) |

#### Exemplo Response `200 OK` (`TopologyResponse`)
```json
{
  "evaluatedAt": "2026-11-20T19:05:00Z",
  "heartbeatTimeoutSeconds": 30,
  "totalEngines": 2,
  "totalOnlineInstances": 2,
  "totalOfflineInstances": 1,
  "totalOutOfSyncInstances": 1,
  "engines": [
    {
      "engineKey": "elegibilidade-credito",
      "engineName": "Elegibilidade de Crédito",
      "registered": true,
      "latestPublishedVersion": 3,
      "onlineCount": 2,
      "offlineCount": 0,
      "outOfSyncCount": 1,
      "instances": [
        {
          "instanceId": "elegibilidade-credito-01",
          "activeVersion": 3,
          "connectivityStatus": "ONLINE",
          "syncStatus": "SYNCHRONIZED",
          "outdated": false,
          "hostAddress": "172.18.0.10",
          "startedAt": "2026-11-20T19:00:55Z",
          "lastHeartbeatAt": "2026-11-20T19:04:55Z"
        },
        {
          "instanceId": "elegibilidade-credito-02",
          "activeVersion": 2,
          "connectivityStatus": "ONLINE",
          "syncStatus": "OUT_OF_SYNC",
          "outdated": true,
          "hostAddress": "172.18.0.11",
          "startedAt": "2026-11-20T18:40:00Z",
          "lastHeartbeatAt": "2026-11-20T19:04:50Z"
        }
      ]
    },
    {
      "engineKey": "alerta-fraude",
      "engineName": "Alerta de Fraude",
      "registered": true,
      "latestPublishedVersion": 1,
      "onlineCount": 0,
      "offlineCount": 1,
      "outOfSyncCount": 0,
      "instances": [
        {
          "instanceId": "alerta-fraude-01",
          "activeVersion": 1,
          "connectivityStatus": "OFFLINE",
          "syncStatus": "SYNCHRONIZED",
          "outdated": false,
          "hostAddress": "172.18.0.12",
          "startedAt": "2026-11-20T18:00:00Z",
          "lastHeartbeatAt": "2026-11-20T19:03:40Z"
        }
      ]
    }
  ]
}
```

#### Mapeamento de Erros (`ProblemDetail` — RFC 9457)
| Status | `code` | Cenário |
| :--- | :--- | :--- |
| `400 Bad Request` | `VALIDATION_ERROR` | Valores inválidos nos filtros `status` (`ONLINE`\|`OFFLINE`) ou `syncStatus` (`SYNCHRONIZED`\|`OUT_OF_SYNC`\|`NO_PUBLISHED_VERSION`) |
| `404 Not Found` | `ENGINE_NOT_FOUND` | `engineKey` inexistente em `GET /api/v1/engines/{engineKey}/instances` |
| `422 Unprocessable Entity` | `RN-001` | `engineKey` fora do padrão `kebab-case` |

---

### 2.3 Mensageria Kafka (KRaft)
- **Tópico produzido (`engine-runtime`) e consumido (`control-plane`):** `plataforma-decisao.runtime.heartbeat.v1`
- **Partition Key:** `engineKey + ":" + instanceId` (garante ordem temporal por instância e distribui heartbeats entre partições).
- **Consumer Group ID (`control-plane`):** `plataforma-decisao.control-plane.topology`
- **Estratégia de Retry / DLT (Control Plane):** `@RetryableTopic(attempts = "3", backOff = @BackOff(delay = 1000, multiplier = 2.0), dltTopicSuffix = "-dlt", exclude = { DeserializationException.class, InvalidEngineKeyException.class, InvalidEngineMetadataException.class })` direcionando falhas permanentes para `plataforma-decisao.runtime.heartbeat.v1-dlt`.
- **Idempotência / Outbox (ADR-0002):** não requer tabela `processed_events` separada; o `MongoRuntimeInstanceRepositoryAdapter` executa upsert atômico condicional por `_id = engineKey + ":" + instanceId` aceitando atualização somente quando `lastHeartbeatAt <= incoming.timestamp`, descartando duplicatas ou eventos atrasados fora de ordem sem efeito colateral.

#### Envelope JSON de Heartbeat (`plataforma-decisao.runtime.heartbeat.v1`)
```json
{
  "eventId": "01934d10-1100-7000-8f44-998877665544",
  "eventType": "plataforma-decisao.runtime.heartbeat",
  "eventVersion": "1.0",
  "occurredAt": "2026-11-20T19:04:55Z",
  "source": "engine-runtime",
  "correlationId": "elegibilidade-credito-01-hb-42",
  "aggregateId": "elegibilidade-credito-01",
  "payload": {
    "engineKey": "elegibilidade-credito",
    "instanceId": "elegibilidade-credito-01",
    "activeVersion": 3,
    "startedAt": "2026-11-20T19:00:55Z",
    "timestamp": "2026-11-20T19:04:55Z",
    "hostAddress": "172.18.0.10"
  }
}
```

---

### 2.4 Modelagem MongoDB
- **Banco / Coleção:** `plataforma_decisao_db` / `runtime_instances` (`RuntimeInstanceDocument`)
- **Estrutura do Documento:**
  - `_id`: `String` (`engineKey + ":" + instanceId`)
  - `engineKey`: `String`
  - `instanceId`: `String`
  - `activeVersion`: `Integer` (nullable — quando o container subiu antes da primeira publicação)
  - `startedAt`: `Instant` UTC
  - `lastHeartbeatAt`: `Instant` UTC
  - `hostAddress`: `String` (nullable)
  - `updatedAt`: `Instant` UTC
- **Índices Obrigatórios:**
  - `{ engineKey: 1, instanceId: 1 }` (`unique: true`, nome `idx_runtime_instances_engine_instance_unique`)
  - `{ engineKey: 1, lastHeartbeatAt: -1 }` (nome `idx_runtime_instances_engine_heartbeat_desc`)
  - `{ lastHeartbeatAt: 1 }` (`expireAfterSeconds: 86400`, nome `idx_runtime_instances_ttl_24h` — remove automaticamente registros de containers efêmeros inativos há mais de 24h)
- **Migração / Retrocompatibilidade:** Coleção nova. Caso chegue heartbeat de um `engineKey` ainda não cadastrado em `engines`, o registro é mantido em `runtime_instances` e exibido no `TopologyResponse` com `registered: false` para diagnóstico rápido de erro de configuração.

---

### 2.5 Impacto Frontend Angular 22+
- **Rotas (lazy-loaded):**
  - `/topology` (`TopologyDashboardPageComponent`) — item permanente no menu lateral/cabeçalho do `LayoutShellComponent`.
  - Seção `"Instâncias em execução"` integrada ao detalhe do motor (`/engines/:engineKey`) consumindo `GET /api/v1/engines/{engineKey}/instances`.
- **Componentes Smart (`pages/`) & Presentational (`ui/`):**
  - **Page:** `TopologyDashboardPageComponent`.
  - **UI (`features/topology/ui/`):**
    - `TopologySummaryCardsComponent` (totais de motores, instâncias `ONLINE`, `OFFLINE` e `DEFASADA`).
    - `EngineTopologyGroupCardComponent` (card agrupado por motor com versão publicada esperada e tabela/lista de instâncias).
    - `InstanceStatusBadgeComponent` (badges distintos para conectividade `ONLINE`/`OFFLINE` e alerta `DEFASADA` quando `outdated === true`).
    - `AutoRefreshControlsComponent` (toggle de atualização automática `5s`/`10s`/pausada + botão `"Atualizar agora"`, limpando intervalos via `DestroyRef`).
- **Store / Service (`data/`) & Signals:**
  - `TopologyApiService` usando `inject(HttpClient)`.
  - `TopologyStore` gerenciando `topology`, `filterEngineKey`, `filterStatus`, `filterSyncStatus`, `autoRefreshIntervalMs`, `loading`, `error` (`ProblemDetail | null`) e `hasOutdatedOrOfflineAlerts` (`computed()`).
- **UX, Erros & Acessibilidade:**
  - Nunca depender apenas de cor para status (`ONLINE`, `OFFLINE`, `DEFASADA` incluem texto explícito + ícone acessível + `aria-label`).
  - Região `aria-live="polite"` anunciando atualização da topologia e presença de alertas; estados `loading` (`aria-busy="true"`), `empty` (`"Nenhuma instância de motor detectada ainda"`) e `error` (`ProblemDetailAlertComponent`).

---

### 2.6 Requisitos Não Funcionais (Segurança, Performance, Observabilidade)
- **Configuração & Limites:**
  - `engine-runtime`: `HEARTBEAT_INTERVAL_MS` (`10000` padrão), `HEARTBEAT_ENABLED` (`true` padrão).
  - `control-plane`: `TOPOLOGY_HEARTBEAT_TIMEOUT_SECONDS` (`30` padrão — deve ser `>= 2 * interval` para tolerar jitter de rede), `TOPOLOGY_INSTANCE_TTL_SECONDS` (`86400`).
- **Performance:** upsert em `runtime_instances` via `MongoTemplate.upsert` com filtro `Query` por `_id` + critério monotônico sem leitura prévia; polling na UI Angular usando `takeUntilDestroyed` sem vazamento de timers.
- **Observabilidade (Logs/Métricas/Tracing):**
  - Métricas Micrometer no Control Plane: gauges `plataforma_decisao_instances_online`, `plataforma_decisao_instances_offline` e `plataforma_decisao_instances_out_of_sync`;
  - Logs estruturados em `DEBUG` no envio periódico (evitando poluir logs em `INFO`) e em `INFO` na mudança de versão/detecção de DLT, com `engineKey`, `instanceId`, `activeVersion` e `correlationId`.

---

### 2.7 Decomposição em Tarefas Técnicas
- [ ] **T1 — Emissão de Heartbeat (`engine-runtime`):** implementar `RuntimeHeartbeat`, `HeartbeatEmissionService`, `KafkaHeartbeatPublisherAdapter`, `HeartbeatScheduler` e `ImmediateHeartbeatOnReloadHook` acoplado ao `SnapshotActivatedHookPort` (`US-005`).
- [ ] **T2 — Domínio & Persistência de Topologia (`control-plane`):** implementar `TopologyStatusCalculator`, `RuntimeInstanceDocument`, índices (incluindo TTL 24h) e upsert monotônico idempotente em `MongoRuntimeInstanceRepositoryAdapter`.
- [ ] **T3 — Consumer Kafka & API REST (`control-plane`):** implementar `RuntimeHeartbeatKafkaListener` (`@RetryableTopic` + `-dlt`), `TopologyController` (`GET /api/v1/topology`, `GET /api/v1/engines/{engineKey}/instances`), DTOs e OpenAPI.
- [ ] **T4 — Frontend Angular 22+ (`features/topology/`):** implementar `TopologyApiService`, `TopologyStore`, `TopologyDashboardPageComponent`, badges acessíveis (`ONLINE`, `OFFLINE`, `DEFASADA`), polling com `DestroyRef` e integração no detalhe do motor.
- [ ] **T5 — Qualidade Completa:** cenários BDD na Camada 3 (DoR), unitários + PITest (`>= 80%`) cobrindo exatamente fronteiras de timeout (`29s`, `30s`, `31s`) e `DEFASADA` em `TopologyStatusCalculator`, Testcontainers (`MongoDBContainer` + `KafkaContainer("apache/kafka:4.2.2")` + `Awaitility`) validando upsert fora de ordem e DLT, Vitest + StrykerJS (`>= 75%`) e Playwright E2E.
- [ ] **T6 — Documentação & Sync do Cofre:** atualizar OpenAPI/AsyncAPI em `docs/`, READMEs, `CHANGELOG.md`, diagrama C4 e Camada 4 da `US-006`.

---

## Camada 3 — Qualidade e Casos de Teste BDD (`garantir-qualidade`)
*(Pendente)*

---

## Camada 4 — Registro de Entrega e Sincronização (`escrever-documentacao`)
*(Pendente)*
