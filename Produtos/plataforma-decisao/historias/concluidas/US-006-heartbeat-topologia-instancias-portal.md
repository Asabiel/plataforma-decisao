---
id: US-006
epico: EP-002
titulo: "Registrar heartbeat das instâncias isoladas e visualizar topologia no portal"
status: concluida
prioridade: media
regras_negocio: [RN-010]
adrs: [ADR-0001, ADR-0002]
atualizado_em: 2026-11-21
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
- [x] **T1 — Emissão de Heartbeat (`engine-runtime`):** implementar `RuntimeHeartbeat`, `HeartbeatEmissionService`, `KafkaHeartbeatPublisherAdapter`, `HeartbeatScheduler` e `ImmediateHeartbeatOnReloadHook` acoplado ao `SnapshotActivatedHookPort` (`US-005`).
- [x] **T2 — Domínio & Persistência de Topologia (`control-plane`):** implementar `TopologyStatusCalculator`, `RuntimeInstanceDocument`, índices (incluindo TTL 24h) e upsert monotônico idempotente em `MongoRuntimeInstanceRepositoryAdapter`.
- [x] **T3 — Consumer Kafka & API REST (`control-plane`):** implementar `RuntimeHeartbeatKafkaListener` (`DefaultErrorHandler` com `DeadLetterPublishingRecoverer` -> `-dlt` seguindo o padrão de `KafkaRuntimeConfig`), `TopologyController` (`GET /api/v1/topology`, `GET /api/v1/engines/{engineKey}/instances`), DTOs e OpenAPI.
- [x] **T4 — Frontend Angular 22+ (`features/topology/`):** implementar `TopologyApiService`, `TopologyStore`, `TopologyDashboardPageComponent`, badges acessíveis (`ONLINE`, `OFFLINE`, `DEFASADA`), polling com `DestroyRef` e integração no detalhe do motor.
- [x] **T5 — Qualidade Completa:** cenários BDD na Camada 3 (DoR), unitários + PITest (`>= 80%`) cobrindo exatamente fronteiras de timeout (`29s`, `30s`, `31s`) e `DEFASADA` em `TopologyStatusCalculator`, Testcontainers (`MongoDBContainer` + `KafkaContainer("apache/kafka:4.2.2")` + `Awaitility`) validando upsert fora de ordem e DLT, Vitest + StrykerJS (`>= 75%`) e Playwright E2E.
- [x] **T6 — Documentação & Sync do Cofre:** atualizar OpenAPI/AsyncAPI em `docs/`, READMEs, `CHANGELOG.md`, diagrama C4 e Camada 4 da `US-006`.

---

## Camada 3 — Qualidade e Casos de Teste BDD (`garantir-qualidade`)

### 3.1 Cenários BDD (Gherkin)
```gherkin
Funcionalidade: Registro de heartbeat das instâncias isoladas e visualização de topologia no Portal

  Contexto:
    Dado que o timeout de heartbeat configurado no Control Plane é de 30 segundos
      E o motor "elegibilidade-credito" está cadastrado com última versão publicada "3"

  Cenário: CT-01 - Emitir heartbeat periódico no runtime e disparo imediato após hot-reload (CA-01)
    Dado que a instância "elegibilidade-credito-01" do "engine-runtime" está ativa
    Quando o agendador periódico executa ou ocorre um hot-reload ativando a versão "3"
    Então um evento de heartbeat contendo "engineKey = elegibilidade-credito", "instanceId = elegibilidade-credito-01", "activeVersion = 3", "startedAt" e "timestamp" é publicado em "plataforma-decisao.runtime.heartbeat.v1" com key "elegibilidade-credito:elegibilidade-credito-01"
    E caso o Kafka esteja temporariamente indisponível, o runtime apenas registra alerta sem interromper a avaliação REST (RN-008)

  Esquema do Cenário: CT-02 - Classificar conectividade (ONLINE/OFFLINE) e sincronia de versão (DEFASADA) com limites exatos (RN-010, CA-02)
    Dado que existe registro da instância "elegibilidade-credito-01" com "activeVersion = <activeVersion>" e último heartbeat há <segundosAtras> segundos
      E a última versão publicada do motor é "<latestPublished>"
    Quando o usuário consulta "GET /api/v1/topology" ou "GET /api/v1/engines/elegibilidade-credito/instances"
    Então a instância deve apresentar conectividade "<conectividade>", sincronização "<syncStatus>" e flag "outdated = <outdated>"

    Exemplos:
      | activeVersion | segundosAtras | latestPublished | conectividade | syncStatus           | outdated |
      | 3             | 29            | 3               | ONLINE        | SYNCHRONIZED         | false    |
      | 3             | 30            | 3               | ONLINE        | SYNCHRONIZED         | false    |
      | 3             | 31            | 3               | OFFLINE       | SYNCHRONIZED         | false    |
      | 2             | 10            | 3               | ONLINE        | OUT_OF_SYNC          | true     |
      | 2             | 45            | 3               | OFFLINE       | OUT_OF_SYNC          | true     |
      | null          | 5             | 3               | ONLINE        | OUT_OF_SYNC          | true     |
      | null          | 5             | null            | ONLINE        | NO_PUBLISHED_VERSION | false    |

  Cenário: CT-03 - Processar múltiplos heartbeats com upsert monotônico preservando o registro mais recente (CA-02)
    Dado que o Control Plane já registrou um heartbeat para "elegibilidade-credito-01" com timestamp "2026-11-20T19:05:00Z" e "activeVersion = 3"
    Quando chega um evento duplicado ou atrasado fora de ordem com timestamp "2026-11-20T19:04:50Z" e "activeVersion = 2"
    Então o upsert condicional descarta a atualização atrasada preservando "timestamp = 2026-11-20T19:05:00Z" e "activeVersion = 3"
    Mas quando chega um heartbeat mais recente com timestamp "2026-11-20T19:05:10Z"
    Então o documento único da instância em "runtime_instances" é atualizado no lugar sem duplicação

  Cenário: CT-04 - Exibir instâncias órfãs (engineKey não cadastrado) com registered=false e filtrar topologia via REST (CA-02)
    Dado que chegou heartbeat de um container configurado com engineKey "motor-nao-cadastrado"
    Quando o usuário consulta "GET /api/v1/topology"
    Então o grupo aparece com "registered = false" e "latestPublishedVersion = null" para diagnóstico
    Quando o usuário consulta com filtro "status=ONLINE&syncStatus=OUT_OF_SYNC"
    Então apenas as instâncias que atendem aos filtros solicitados são retornadas

  Esquema do Cenário: CT-05 - Tratar parâmetros inválidos e motor inexistente nas rotas de topologia
    Quando o cliente chama "<chamada>"
    Então o sistema responde com status <statusHttp> e código "<codigoErro>"

    Exemplos:
      | chamada                                                       | statusHttp | codigoErro       |
      | GET /api/v1/topology?status=DESCONHECIDO                      | 400        | VALIDATION_ERROR |
      | GET /api/v1/engines/motor-inexistente/instances               | 404        | ENGINE_NOT_FOUND |
      | GET /api/v1/engines/Chave_Invalida/instances                  | 422        | RN-001           |

  Cenário: CT-06 - Encaminhar heartbeats inválidos para a DLT no Control Plane após retentativas
    Dado que uma mensagem corrompida ou com "engineKey" inválido chega no tópico "plataforma-decisao.runtime.heartbeat.v1"
    Quando o consumidor do Control Plane processa a mensagem
    Então o evento inválido é encaminhado para a DLT "plataforma-decisao.runtime.heartbeat.v1-dlt" sem derrubar o consumidor

  Cenário: CT-07 - Visualizar painel de Topologia, alertas acessíveis e auto-refresh no Portal Angular (CA-03)
    Dado que existem instâncias "ONLINE", "OFFLINE" e "DEFASADA" retornadas pela API de topologia
    Quando o engenheiro acessa a rota "/topology" (ou a seção "Instâncias em execução" em "/engines/elegibilidade-credito")
    Então o Portal exibe cards de resumo com totais, badges com texto explícito (ONLINE, OFFLINE, DEFASADA) sem depender apenas de cor
    E permite filtrar por motor/status, acionar "Atualizar agora" e alternar a atualização automática anunciando em região aria-live="polite"
    E quando não há nenhuma instância detectada, exibe o estado vazio "Nenhuma instância de motor detectada ainda"
```

### 3.2 Matriz de Rastreabilidade
| Regra (`RN`) | Critério (`CA`) | Caso BDD (`CT`) | Camada de Teste Automatizado |
| :--- | :--- | :--- | :--- |
| `RN-010` | `CA-02`, `CA-03` | `CT-02`, `CT-04`, `CT-07` | Unitário (`TopologyStatusCalculatorTest`, `TopologyQueryServiceTest`) + WebMvc (`TopologyControllerTest`) + Vitest (`TopologyDashboardPage`, `InstanceStatusBadge`) + Playwright E2E |
| `—` | `CA-01` | `CT-01` | Unitário (`HeartbeatEmissionServiceTest`, `ImmediateHeartbeatOnReloadHookTest`) + Integração (`EngineRuntimeHeartbeatIT` + `KafkaContainer`) |
| `—` | `CA-02` | `CT-03`, `CT-05`, `CT-06` | Unitário (`MongoRuntimeInstanceRepositoryAdapterTest`) + Integração (`TopologyControlPlaneIT` com `MongoDBContainer` + `KafkaContainer` + `Awaitility` + DLT) |

### 3.3 Alvos de Qualidade e Mutação
- **Testes Unitários Backend (JUnit 6 + AssertJ + Mockito):** fronteiras exatas de `29s`, `30s` e `31s` em `TopologyStatusCalculator`, combinação ortogonal `ONLINE`/`OFFLINE` x `SYNCHRONIZED`/`OUT_OF_SYNC`/`NO_PUBLISHED_VERSION`, emissão periódica e imediata de heartbeat.
- **Mutação Backend (PITest `1.30.2`):** `>= 80%` (meta `>= 85%`) sobre `com.plataformadecisao.controlplane.topology.{domain,application}.*` e `com.plataformadecisao.runtime.heartbeat.{domain,application}.*`.
- **Integração Backend (Testcontainers `MongoDBContainer("mongo:8")` + `KafkaContainer("apache/kafka:4.2.2")` + `Awaitility`):** `TopologyControlPlaneIT.java` validando índice TTL 24h (`idx_runtime_instances_ttl_24h`), upsert monotônico fora de ordem e encaminhamento à DLT `plataforma-decisao.runtime.heartbeat.v1-dlt`.
- **Testes Unitários & Mutação Frontend (Vitest + StrykerJS):** specs para `TopologyApiService`, `TopologyStore`, `InstanceStatusBadgeComponent`, `AutoRefreshControlsComponent` (limpeza de timer com `DestroyRef`) e `TopologyDashboardPageComponent` com StrykerJS `>= 75%` (meta `>= 80%`).
- **E2E (Playwright Chromium):** renderização de instâncias `ONLINE`/`OFFLINE`/`DEFASADA`, filtros, estado vazio e atualização manual.

### 3.4 Validação do Gate DoR (Checklist Aprovada em 2026-11-20)
- [x] **Camada 1 (Negócio):** narrativa clara, critérios `CA-01`..`CA-03` objetivos e regra `RN-010` registrada em [regras-negocio.md](../../contexto/regras-negocio.md).
- [x] **Camada 2 (Técnica):** arquitetura alinhada às [ADR-0001](../../contexto/adrs/ADR-0001-arquitetura-multimodulo-control-execution-plane.md) e [ADR-0002](../../contexto/adrs/ADR-0002-modelo-regras-outbox-fanout-runtime.md), tópico `plataforma-decisao.runtime.heartbeat.v1`, upsert monotônico com TTL 24h em `runtime_instances`, endpoints REST, impacto Angular (`features/topology/`), RNFs e tarefas `T1`..`T6` completos.
- [x] **Camada 3 (BDD):** cenários `CT-01`..`CT-07` cobrindo emissão/hook, fronteiras de timeout/defasagem, upsert fora de ordem, DLT e UI acessível com matriz de rastreabilidade.
- [x] **Fatiamento Vertical:** história pronta e movida para `historias/refinadas/` (DoR aprovado).

---

## Camada 4 — Registro de Entrega e Sincronização (`escrever-documentacao`)

- **Data de conclusão:** `2026-11-21`
- **Escopo entregue e verificado:**
  - **Execution Plane (`engine-runtime` — `com.plataformadecisao.runtime.heartbeat`):** `RuntimeHeartbeat` (`partitionKey() = engineKey.value() + ":" + instanceId`), `EmitHeartbeatUseCase`, `HeartbeatPublisherPort`, `HeartbeatEmissionService` (captura `RuntimeException` com log `WARN` preservando `RN-008`), `KafkaHeartbeatPublisherAdapter` (Jackson 3 `JsonMapper`, envelope `1.0`, tópico `plataforma-decisao.runtime.heartbeat.v1`), `HeartbeatBeanConfig` (`@Primary SnapshotActivatedHookPort immediateHeartbeatOnReloadHook`) e `HeartbeatScheduler` (`@EnableScheduling`, `@ConditionalOnProperty("app.heartbeat.enabled")`).
  - **Control Plane (`control-plane` — `com.plataformadecisao.controlplane.topology`):** `TopologyStatusCalculator` (`29s`/`30s` -> `ONLINE`, `31s` -> `OFFLINE`; `SYNCHRONIZED`/`OUT_OF_SYNC`/`NO_PUBLISHED_VERSION`), `HeartbeatIngestionService`, `TopologyQueryService` (incluindo instâncias órfãs com `registered = false`), `RuntimeInstanceDocument` (`runtime_instances` com índices `idx_runtime_instances_engine_instance_unique`, `idx_runtime_instances_engine_heartbeat_desc` e TTL 24h `idx_runtime_instances_ttl_24h`), `MongoRuntimeInstanceRepositoryAdapter` (`mongoTemplate.upsert` monotônico por `lastHeartbeatAt`), `RuntimeHeartbeatKafkaListener` (`groupId = plataforma-decisao.control-plane.topology`), `TopologyKafkaConfig` (*nota:* adotado `DefaultErrorHandler` + `DeadLetterPublishingRecoverer` -> `plataforma-decisao.runtime.heartbeat.v1-dlt` para consistência com `KafkaRuntimeConfig` no lugar de `@RetryableTopic`), `TopologyController` (`GET /api/v1/topology`, `GET /api/v1/engines/{engineKey}/instances`) e `TopologyBeanConfig` (`MeterBinder` com `plataforma_decisao_instances_online`, `plataforma_decisao_instances_offline`, `plataforma_decisao_instances_out_of_sync`).
  - **Frontend Angular 22+ (`features/topology/`):** `TopologyApiService`, `TopologyStore`, `TopologyDashboardPageComponent` (`/topology`), `InstanceStatusBadgeComponent`, `TopologySummaryCardsComponent`, `AutoRefreshControlsComponent` (limpeza com `DestroyRef`), `EngineTopologyGroupCardComponent`, link `Topologia` no shell e seção `Instâncias em execução` em `EngineDetailPageComponent`.
- **Evidências de Qualidade (Gate DoD):**
  - **Backend Maven (`.\mvnw.cmd verify`):** **`223/223`** testes passando (`0` falhas, `0` skips): `47` (`decision-core`) + `123` unit/`@WebMvcTest` (`control-plane`) + `12` Testcontainers ITs (`control-plane` com `mongo:8` e `apache/kafka:4.2.2`, incluindo `TopologyControlPlaneIT`) + `40` unit/`@WebMvcTest` (`engine-runtime`) + `1` `EngineRuntimeIT`.
  - **Mutação PITest (`.\mvnw.cmd test-compile org.pitest:pitest-maven:mutationCoverage`):** `decision-core` **`83%`** (`228/276`, line coverage `648/681 = 95%`, `5` sem cobertura); `control-plane` **`86%`** (`267/311`, line coverage `723/731 = 99%`, `5` sem cobertura); `engine-runtime` **`90%`** (`57/63`, line coverage `202/202 = 100%`, `0` sem cobertura, *test strength* `90%`).
  - **Pureza Hexagonal:** `117` arquivos Java verificados em `decision-core` e `{control-plane,engine-runtime}/.../{domain,application}` com **`0`** imports proibidos (`Spring/Jackson/Jakarta/BSON`).
  - **Frontend Vitest, Build & Auditoria Angular 22+:** `npm.cmd test` com **`37` arquivos / `87` testes** passando (`0` falhas, `0` skips); `npm.cmd run build` concluído (`Application bundle generation complete`); auditoria em `56` arquivos `ts`/`html` não-spec com **`0`** padrões legados e **`22/22`** `@Component` usando `ChangeDetectionStrategy.OnPush`.
  - **Mutação StrykerJS (`features/topology/`):** **`77,78%`** total (`81,55%` cobertos; `84` mortos, `19` sobreviventes, `5` sem cobertura; acima do threshold `75%`).
  - **Playwright E2E (`npm.cmd run test:e2e`):** **`10/10`** fluxos em Chromium passando tanto com mock (`38.2s`) quanto contra backend/infra reais (`$env:E2E_LIVE_BACKEND='true'`, `22.9s`).
  - **Validação Integrada Local (Fase 7):** `engine-runtime :8081` (`ENGINE_KEY=motor-validacao-e2e`, `INSTANCE_ID=validacao-1`) convergiu `v1 -> v2` em **`0.59s`** (`18:23:09.342Z -> 18:23:09.935Z`) via `ImmediateHeartbeatOnReloadHook`, refletindo `ONLINE` e `SYNCHRONIZED` em `GET /api/v1/engines/motor-validacao-e2e/instances`.
- **Sincronização do Cofre & Documentação:**
  - `RN-010` promovida para `ativa` em `contexto/regras-negocio.md`.
  - `EP-002` atualizado (`US-006` -> `concluida`) em `contexto/epicos/EP-002-runtime-isolado-sincrono-observabilidade.md`.
  - Sincronizados `README.md`, `apps/backend/README.md`, `apps/frontend/README.md`, `docs/contratos-rest-control-plane.md`, `docs/contratos-rest-engine-runtime.md`, `CHANGELOG.md` e `contexto/estado-sessao.md`.
