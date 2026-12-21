---
id: US-014
epico: EP-003
titulo: "Registrar heartbeat de instâncias Apache KIE e visualizar topologia dedicada no Portal"
status: concluida
prioridade: media
regras_negocio: [RN-008, RN-010, RN-013, RN-016]
adrs: [ADR-0001, ADR-0002, ADR-0003]
atualizado_em: 2026-12-21
tags: [historia, apache-kie, dmn, heartbeat, topologia, observabilidade, ep-003]
---

# US-014 — Registrar heartbeat de instâncias Apache KIE e visualizar topologia dedicada no Portal

> **História Evolutiva em 4 Camadas:** Consulte [quality-gates.md](../../../../vault/04-qualidade/quality-gates.md) para validar DoR e DoD.

---

## Camada 1 — Visão de Negócio (`criar-historia-negocio`)

### 1.1 Contexto e Valor de Negócio
Com os containers isolados `kie-engine-runtime` em operação (`US-013`), o Engenheiro de Plataforma (`PER-02`) e o Analista de Regras (`PER-01`) precisam saber, em tempo real na própria área DMN do Portal (e diferenciadamente na topologia geral), quais instâncias Apache KIE estão vivas (`ONLINE`/`OFFLINE`) e se alguma réplica ficou em versão anterior (`DEFASADA`).

Para evitar mistura operacional com os motores de Tabela de Decisão nativos, o sinal de *heartbeat* e os painéis de controle precisam identificar explicitamente o tipo do motor (`APACHE_KIE_DMN` vs `NATIVE`).

### 1.2 Narrativa da História
- **Como** Engenheiro de Plataforma / SRE (`PER-02`)
- **Quero** visualizar na área exclusiva DMN do Portal (e diferenciadamente na topologia) o status em tempo real e a versão compilada ativa de cada instância `kie-engine-runtime`, além de dispor de ambiente Compose multi-instância pronto para subir os runtimes KIE
- **Para que** eu confirme rapidamente a convergência após publicações de modelos `.dmn` e identifique containers defasados ou offline sem confundir com instâncias nativas.

### 1.3 Regras de Negócio Vinculadas
*(Todas registradas em [regras-negocio.md](../../contexto/regras-negocio.md))*
- `RN-008`: Falhas de envio de heartbeat nunca podem bloquear ou degradar a avaliação REST síncrona em `kie-engine-runtime`.
- `RN-010`: Janela de conectividade (`ONLINE`/`OFFLINE`, padrão `30s`) e detecção de versão defasada (`DEFASADA` quando `activeVersion != latestPublishedVersion`).
- `RN-013`: Segregação operacional na área exclusiva DMN (`APACHE_KIE_DMN` vs `NATIVE`).
- `RN-016` *(proposta)*: Identificação obrigatória de `engineType` (`APACHE_KIE_DMN` vs `NATIVE`) nos heartbeats e diferenciação explícita por chave composta `(engineType, engineKey)` na topologia global e nas consultas segregadas.

### 1.4 Critérios de Aceite de Negócio
- `CA-01` **Emissão periódica e pós-reload em `kie-engine-runtime`:** Cada instância `kie-engine-runtime` emite heartbeat periódico e disparo imediato logo após ativar/pré-compilar um novo snapshot `.dmn`, identificando `engineKey`, `instanceId`, `engineType = APACHE_KIE_DMN`, `activeVersion` e timestamps, mantendo avaliações `/evaluate` íntegras mesmo se o broker falhar (`RN-008`).
- `CA-02` **Ingestão monotônica e classificação por tipo (`RN-016`):** O Control Plane registra os heartbeats com garantia monotônica (`lastHeartbeatAt`), TTL automático de limpeza e cálculo de `ONLINE`/`OFFLINE`/`DEFASADA` comparando `activeVersion` contra a última versão publicada do respectivo motor DMN, permitindo filtragem por `engineType`.
- `CA-03` **Visibilidade dedicada na área DMN e Topologia:** A tela de detalhes do motor DMN exibe a seção de instâncias em execução filtrada para aquele motor; o painel exclusivo/filtro DMN mostra apenas instâncias `APACHE_KIE_DMN` e o painel `/topology` exibe claramente o badge de tipo (`KIE DMN` vs `Nativo`), garantindo que motores nativos não sofram regressão.
- `CA-04` **Execução local multi-instância:** Arquivo Compose dedicado permite subir múltiplas instâncias `kie-engine-runtime` em rede local conectadas ao Control Plane e Kafka para testes e demonstrações.

### 1.5 Escopo, Fora de Escopo e Dependências
- **Inclui:**
  - Módulo `heartbeat` em `kie-engine-runtime` acoplado à ativação de snapshot DMN compilado.
  - Evolução compatível da ingestão/consulta de topologia com `engineType` (`NATIVE` default retrocompatível para instâncias antigas e `APACHE_KIE_DMN` para os runtimes KIE).
  - Visualização de instâncias na área `/kie-engines` + filtro/badge por tipo em `/topology` + Compose local para runtimes KIE.
- **Não inclui (fora de escopo desta fatia):**
  - Alertas externos por e-mail/Slack/PagerDuty ou autoescalonamento Kubernetes.
- **Diretriz de Mitigação:** preservar retrocompatibilidade de contratos para `engineType = NATIVE` quando ausente em eventos anteriores e filtrar estritamente por tipo na área exclusiva KIE/DMN.
- **Dependências:** `US-006` (`Topologia base`) e `US-013` (`kie-engine-runtime`).

---

## Camada 2 — Refinamento Técnico / Engenharia de Software (`refinar-historia-tecnica`)

### 2.1 Análise de Impacto Arquitetural
- **Decisão Técnica Crítica (Resolução de Colisão `engineKey` entre `NATIVE` e `APACHE_KIE_DMN`):**
  - Como `engines` (`US-001`) e `kie_engines` (`US-009`) possuem coleções e validações independentes, um mesmo `engineKey` pode teoricamente existir nos dois domínios. Para eliminar qualquer colisão em `runtime_instances` e na agregação de `/api/v1/topology`, a `US-014` adota **chave composta explícita `(engineType, engineKey)`** (`EngineTopologyKey`) em todo o contexto `topology/`.
- **Contexto / Módulos afetados:**
  - **Backend `kie-engine-runtime` (`com.plataformadecisao.kieruntime.heartbeat`):**
    - `application.yml`: adicionar `app.kafka.topics.runtime-heartbeat` (`plataforma-decisao.runtime.heartbeat.v1`) e `app.heartbeat.{enabled,initial-delay-ms,interval-ms,send-timeout-ms}`.
    - `pom.xml`: adicionar `com.plataformadecisao.kieruntime.heartbeat.domain.*` e `com.plataformadecisao.kieruntime.heartbeat.application.*` (e `heartbeat.*Test`) na configuração do `pitest-maven`.
    - `domain/model/KieRuntimeHeartbeat.java` (`engineType = APACHE_KIE_DMN`, `engineKey`, `instanceId`, `activeVersion`, `startedAt`, `timestamp`, `hostAddress`, `compilationTimeMs`), `domain/port/in/EmitKieHeartbeatUseCase` e `domain/port/out/KieHeartbeatPublisherPort`.
    - `application/service/KieHeartbeatEmissionService`: registra falhas de broker apenas em `WARN`, sem propagar exceções (`RN-008`).
    - `adapter/out/messaging/KafkaKieHeartbeatPublisherAdapter` + `config/KieHeartbeatScheduler` + `config/ImmediateKieHeartbeatOnReloadHook` (implementando `KieSnapshotActivatedHookPort` criado na `US-013`) + `config/KieHeartbeatBeanConfig`.
  - **Backend `engine-runtime` (evolução leve retrocompatível — opcional/recomendada):**
    - Incluir `"engineType": "NATIVE"` no `HeartbeatPayload` mantendo compatibilidade total caso instâncias antigas ainda omitam o campo (pois o `control-plane` assume `NATIVE` como default).
  - **Backend `control-plane` (`topology/`):**
    - `domain/model/`: novo enum `TopologyEngineType` (`NATIVE`, `APACHE_KIE_DMN`, com helper `fromRawOrDefault(String)` mapeando `null`/branco para `NATIVE`), novo record `EngineTopologyKey(TopologyEngineType engineType, String engineKey)`. Evoluir `RuntimeInstanceRecord`, `EngineTopologySummary`, `InstanceTopologyView` e `TopologyFilter` (adicionando `TopologyEngineType engineType` opcional).
    - `domain/port/in/`: evoluir `RecordHeartbeatCommand` (`engineType`) e adicionar `ListKieEngineInstancesUseCase` (ou sobrecarga `listByEngineTypeAndKey`).
    - `domain/port/out/`: evoluir `EngineCatalogPort` (agregando `engines` como `NATIVE` e `kie_engines` como `APACHE_KIE_DMN` e expondo `findByEngineTypeAndKey(TopologyEngineType, EngineKey)`) e `RuntimeInstanceRepositoryPort.findByEngineTypeAndKey(...)`.
    - `application/service/`: `HeartbeatIngestionService` compõe `id = engineType.name() + ":" + engineKey + ":" + instanceId`; `TopologyQueryService` agrupa por `EngineTopologyKey` e implementa consulta segregada para `APACHE_KIE_DMN` (`KieEngineNotFoundException` se ausente em `kie_engines`).
    - `adapter/in/messaging/HeartbeatJsonMapper`: lê campo opcional `engineType` com default `NATIVE` e falha como permanente se receber valor desconhecido.
    - `adapter/in/web/`: `TopologyController` adiciona `@RequestParam(required = false) TopologyEngineType engineType` em `GET /api/v1/topology` e expõe `GET /api/v1/kie-engines/{engineKey}/instances`, mantendo `GET /api/v1/engines/{engineKey}/instances` restrito a `NATIVE`.
    - `adapter/out/persistence/`: `RuntimeInstanceDocument`, `SpringDataRuntimeInstanceRepository`, `MongoRuntimeInstanceRepositoryAdapter` (gravando `engineType`, lendo documentos legados sem `engineType` como `NATIVE` e incluindo `engineType == "NATIVE"` ou ausente/`null` ao consultar `findByEngineTypeAndKey(NATIVE, key)`), `MongoEngineCatalogAdapter` (injetando `SpringDataEngineRepository` + `SpringDataKieEngineRepository`, já que `EngineRepositoryPort` é paginado e não expõe `findAll()`) e **`TopologyIndexMigrationConfig`** para remover os índices legados `idx_runtime_instances_engine_instance_unique` e `idx_runtime_instances_engine_heartbeat_desc` (caso existam) antes de assegurar os novos índices compostos `(engineType, engineKey, instanceId)` e `(engineType, engineKey, lastHeartbeatAt)`.
  - **Infraestrutura Local (`Produtos/plataforma-decisao/infra/local/`):**
    - Novo arquivo [docker-compose.kie-runtimes.yml](../../infra/local/docker-compose.kie-runtimes.yml) conectado à rede `local_dev-local-net`, usando portas host **`:8091`**, **`:8092`** e **`:8093`** (evitando conflito com `:8080` Control Plane, `:8081..:8083` `engine-runtime`, `:8085` Kafbat UI e `:8086` Mongo Express), pré-alinhado com os motores de exemplo da `US-015`:
      - `kie-runtime-credito-1` (`pd-kie-runtime-credito-1`, `:8091 -> 8081`, `ENGINE_KEY=credito-scorecard-dmn`, `INSTANCE_ID=kie-credito-1`)
      - `kie-runtime-credito-2` (`pd-kie-runtime-credito-2`, `:8092 -> 8081`, `ENGINE_KEY=credito-scorecard-dmn`, `INSTANCE_ID=kie-credito-2`)
      - `kie-runtime-seguro-1` (`pd-kie-runtime-seguro-1`, `:8093 -> 8081`, `ENGINE_KEY=elegibilidade-seguro-dmn`, `INSTANCE_ID=kie-seguro-1`)
  - **Frontend Angular (`features/kie-engines/` + `features/topology/`):**
    - Nova rota lazy `/kie-engines/topology` (`KieTopologyPageComponent`), substituição do card obsoleto de roadmap em `KieEngineDetailPageComponent` pela seção real **Instâncias DMN em Execução**, link `Topologia DMN` em `KieEngineListPageComponent`, evoluções retrocompatíveis no painel `/topology` (`engineType` filter + badges `KIE DMN` vs `Nativo`) e atualização de `apps/frontend/e2e/support/mock-engines-api.ts` para suportar `engineType` em `/api/v1/topology` e `/api/v1/kie-engines/:engineKey/instances` sem regredir os 14 testes E2E existentes.
- **Decisões Arquiteturais / ADRs:** Nenhuma nova ADR necessária; segue [ADR-0002](../../contexto/adrs/ADR-0002-modelo-regras-outbox-fanout-runtime.md) (topologia reativa + monotonicidade + TTL 24h) e [ADR-0003](../../contexto/adrs/ADR-0003-motor-apache-kie-dmn.md) (segregação `RN-013` + `RN-016`).

### 2.2 Contratos REST (OpenAPI)

| Método e Rota | Request / Query Params | Response (`2xx`) | Erros (`ProblemDetail` — RFC 9457) | Idempotência |
| :--- | :--- | :--- | :--- | :--- |
| `GET /api/v1/topology` | `?engineKey=&engineType=NATIVE\|APACHE_KIE_DMN&status=ONLINE\|OFFLINE&syncStatus=SYNCHRONIZED\|OUT_OF_SYNC\|NO_PUBLISHED_VERSION` | `200 OK` + `TopologyResponse` (com `engineType` em cada grupo e instância) | `400` (`VALIDATION_ERROR` enum inválido), `422` (`RN-001` `engineKey` inválido) | Sim (`GET`) |
| `GET /api/v1/engines/{engineKey}/instances` | Path `{engineKey}` | `200 OK` + `EngineTopologyResponse` (`engineType: "NATIVE"` exclusivo) | `404` (`ENGINE_NOT_FOUND`), `422` (`RN-001`) | Sim (`GET`) |
| `GET /api/v1/kie-engines/{engineKey}/instances` | Path `{engineKey}` | `200 OK` + `EngineTopologyResponse` (`engineType: "APACHE_KIE_DMN"` exclusivo) | `404` (`KIE_ENGINE_NOT_FOUND`), `422` (`RN-001`) | Sim (`GET`) |

**Exemplo de Resposta JSON (`GET /api/v1/topology?engineType=APACHE_KIE_DMN`):**

```json
{
  "evaluatedAt": "2026-11-22T22:30:00Z",
  "heartbeatTimeoutSeconds": 30,
  "totalEngines": 1,
  "totalOnlineInstances": 2,
  "totalOfflineInstances": 0,
  "totalOutOfSyncInstances": 0,
  "engines": [
    {
      "engineKey": "credito-scorecard-dmn",
      "engineName": "Motor de Crédito Scorecard DRD",
      "engineType": "APACHE_KIE_DMN",
      "registered": true,
      "latestPublishedVersion": 1,
      "onlineCount": 2,
      "offlineCount": 0,
      "outOfSyncCount": 0,
      "instances": [
        {
          "instanceId": "kie-credito-1",
          "engineType": "APACHE_KIE_DMN",
          "activeVersion": 1,
          "connectivityStatus": "ONLINE",
          "syncStatus": "SYNCHRONIZED",
          "outdated": false,
          "startedAt": "2026-11-22T22:28:10Z",
          "lastHeartbeatAt": "2026-11-22T22:29:55Z",
          "hostAddress": "pd-kie-runtime-credito-1"
        }
      ]
    }
  ]
}
```

### 2.3 Mensageria Kafka (KRaft)
- **Tópicos produzidos (`kie-engine-runtime`) / consumidos (`control-plane`):** `${APP_KAFKA_TOPICS_RUNTIME_HEARTBEAT:plataforma-decisao.runtime.heartbeat.v1}` (DLT: `${APP_KAFKA_TOPICS_RUNTIME_HEARTBEAT_DLT:plataforma-decisao.runtime.heartbeat.v1-dlt}`).
- **Partition Key:** `engineType + ":" + engineKey + ":" + instanceId` (`APACHE_KIE_DMN:credito-scorecard-dmn:kie-credito-1`).
- **Evolução `BACKWARD-compatible` do Payload (Envelope `1.0`):**
  - Mantém todos os campos existentes (`engineKey`, `instanceId`, `activeVersion`, `startedAt`, `timestamp`, `hostAddress`) e adiciona os campos opcionais **`engineType`** (`"APACHE_KIE_DMN"` no `kie-engine-runtime`, `"NATIVE"` default quando ausente no `control-plane`) e **`compilationTimeMs`** (`Double` nullable — opcional para diagnósticos sem quebrar consumidores anteriores).
- **Estratégia de Retry / DLT:** `DefaultErrorHandler` com `DeadLetterPublishingRecoverer` para `plataforma-decisao.runtime.heartbeat.v1-dlt`, backoff exponencial (`1000ms`, `x2.0`, `3` tentativas) e encaminhamento imediato à DLT se `HeartbeatDeserializationException`, `InvalidEngineKeyException` ou `engineType` inválido.
- **Disparo no `kie-engine-runtime`:** agendamento periódico (`HEARTBEAT_INTERVAL_MS`, padrão `10000 ms`, `HEARTBEAT_INITIAL_DELAY_MS=1000`, `HEARTBEAT_SEND_TIMEOUT_MS=2000`) + disparo imediato via `ImmediateKieHeartbeatOnReloadHook` ao finalizar a pré-compilação/*hot-reload*.

### 2.4 Modelagem MongoDB (`plataforma_decisao_db`)
- **Coleção impactada:** `runtime_instances`
- **Estrutura de documento (`RuntimeInstanceDocument`):**
  - `_id`: `String` composto `<engineType>:<engineKey>:<instanceId>` (ex.: `APACHE_KIE_DMN:credito-scorecard-dmn:kie-credito-1`)
  - `engineType`: `String` (`"NATIVE"` | `"APACHE_KIE_DMN"`)
  - `engineKey`: `String`
  - `instanceId`: `String`
  - `activeVersion`: `Integer` (nullable)
  - `startedAt`: `Instant` (UTC)
  - `lastHeartbeatAt`: `Instant` (UTC — filtro monotônico condicional `lastHeartbeatAt <= incoming.timestamp` + TTL `24h`)
  - `hostAddress`: `String` (nullable)
  - `updatedAt`: `Instant` (UTC)
- **Índices obrigatórios:**
  - `idx_runtime_instances_type_engine_instance_unique`: `{ engineType: 1, engineKey: 1, instanceId: 1 }` (`unique: true`) — substitui `idx_runtime_instances_engine_instance_unique` para evitar colisão entre motores `NATIVE` e `APACHE_KIE_DMN` homônimos.
  - `idx_runtime_instances_type_engine_heartbeat_desc`: `{ engineType: 1, engineKey: 1, lastHeartbeatAt: -1 }`
  - `idx_runtime_instances_ttl_24h`: `{ lastHeartbeatAt: 1 }` (`expireAfter = "24h"`)
- **Migração / Retrocompatibilidade:** Ao inicializar em banco local já populado pela `US-006`, `TopologyIndexMigrationConfig` verifica `mongoTemplate.indexOps(RuntimeInstanceDocument.class).getIndexInfo()` e remove `idx_runtime_instances_engine_instance_unique` caso ainda exista; documentos legados sem `engineType` são interpretados como `NATIVE` na leitura e expiram naturalmente em até `24h` pelo TTL.

### 2.5 Impacto Frontend Angular 22+
- **Rotas:**
  - Adicionar em `kie-engines.routes.ts` a rota lazy **`path: 'topology'`** (`KieTopologyPageComponent`) **ANTES** da rota parametrizada **`path: ':engineKey'`** — evitando que o roteador Angular interprete `/kie-engines/topology` como `engineKey = "topology"`.
- **Componentes Smart (`pages/`) & Presentational (`ui/`):**
  - **`features/kie-engines/`:**
    - `pages/kie-topology/kie-topology.page.{ts,html,scss}`: dashboard dedicado exclusivamente a `APACHE_KIE_DMN` (filtra automaticamente `engineType = APACHE_KIE_DMN`), reutilizando `TopologySummaryCardsComponent`, `AutoRefreshControlsComponent` (`DestroyRef` — `10s`) e `EngineTopologyGroupCardComponent`.
    - `KieEngineListPageComponent`: botão/link `Topologia DMN` no cabeçalho apontando para `/kie-engines/topology`.
    - `KieEngineDetailPageComponent`: nova seção **Instâncias DMN em Execução** consumindo `GET /api/v1/kie-engines/{engineKey}/instances`, com atualização manual e badge `ONLINE`/`OFFLINE`/`DEFASADA`.
  - **`features/topology/`:**
    - `TopologyDashboardPageComponent` + `EngineTopologyGroupCardComponent`: adicionar filtro `Tipo de Motor` (`Todos`, `Nativo`, `KIE DMN`), badge visual `KIE DMN` vs `Nativo` em cada card e link de detalhe direcionado pelo tipo (`/kie-engines/:engineKey` quando `APACHE_KIE_DMN`, `/engines/:engineKey` quando `NATIVE`); atualizar `track` nos blocos `@for` para `group.engineType + ':' + group.engineKey`.
- **Store / Service (`data/` & `models/`) & Signals:**
  - `features/topology/models/topology.model.ts`: tipo `TopologyEngineType = 'NATIVE' | 'APACHE_KIE_DMN'`, campo `engineType` em `EngineTopologyGroup` e `InstanceTopologyView`, filtro `engineType?: TopologyEngineType | null`.
  - `features/topology/data/topology-api.service.ts` e `topology.store.ts`: suportar query param `engineType` e novo método `getKieEngineInstances(engineKey)` (ou método dedicado em `kie-engines/data/` consumindo o endpoint segregado `/api/v1/kie-engines/{engineKey}/instances`).
- **UX, Erros & Acessibilidade:** `ChangeDetectionStrategy.OnPush`, `0` diretivas legadas, `aria-live="polite"` para atualização automática, contraste WCAG AA para os badges `KIE DMN` / `Nativo`, estados `loading`/`empty`/`error` com `ProblemDetailAlertComponent`. Preservar bundle inicial `< 310 kB`.

### 2.6 Requisitos Não Funcionais (Segurança, Performance, Observabilidade)
- **Segurança & Resiliência:** Validação estrita de `ENGINE_KEY` (`RN-001`) e `engineType`; erro de broker no `kie-engine-runtime` captura exceção em `WARN` sem afetar `/evaluate` (`RN-008`).
- **Performance & Limites:** Timeout de envio de heartbeat no produtor Kafka fixado em `2000ms` (`HEARTBEAT_SEND_TIMEOUT_MS`); leitura/cálculo em memória O(N) em `TopologyQueryService`.
- **Observabilidade (Logs/Métricas/Tracing):** Preservar os gauges totais existentes `plataforma_decisao_instances_online`, `plataforma_decisao_instances_offline` e `plataforma_decisao_instances_out_of_sync`, adicionando opcionalmente métrica segmentada `plataforma_decisao_instances_by_type` (`tags: engineType, status`) no `TopologyBeanConfig`. Logs de ingestão/envio com `correlationId`, `engineType`, `engineKey`, `instanceId` e `activeVersion` (sem payloads de negócio).

### 2.7 Decomposição em Tarefas Técnicas
- [x] **T1 — `kie-engine-runtime` Heartbeat & Immediate Reload Hook:** Implementar `KieRuntimeHeartbeat`, `KieHeartbeatEmissionService`, `KafkaKieHeartbeatPublisherAdapter`, `KieHeartbeatScheduler` e `ImmediateKieHeartbeatOnReloadHook` acoplado ao `KieSnapshotActivatedHookPort`.
- [x] **T2 — `control-plane` Domínio & Persistência Composta de Topologia:** Evoluir `topology/{domain,application}` com `TopologyEngineType` e `EngineTopologyKey`, `CompositeEngineCatalogAdapter` (`engines` + `kie_engines`), `RuntimeInstanceDocument` (`_id = engineType:engineKey:instanceId`), `TopologyIndexMigrationConfig` e fallback compatível `NATIVE` no `HeartbeatJsonMapper` (e emitir `engineType: NATIVE` no `engine-runtime`).
- [x] **T3 — `control-plane` REST API & OpenAPI:** Atualizar `TopologyController` (`/api/v1/topology?engineType=...` e `/api/v1/kie-engines/{engineKey}/instances`), `TopologyWebMapper`, DTOs e handlers de validação.
- [x] **T4 — Docker Compose Local KIE Runtimes:** Criar `Produtos/plataforma-decisao/infra/local/docker-compose.kie-runtimes.yml` com os 3 containers KIE nas portas `:8091`, `:8092` e `:8093` conectados à `local_dev-local-net`.
- [x] **T5 — Frontend Angular (`features/kie-engines` & `features/topology`):** Implementar rota lazy `/kie-engines/topology` (antes de `:engineKey`), seção de instâncias em `KieEngineDetailPageComponent`, filtro/badge `KIE DMN` vs `Nativo` em `TopologyDashboardPageComponent`/`EngineTopologyGroupCardComponent` e testes Vitest + StrykerJS `>= 75%` + Playwright `e2e/kie-topology.spec.ts`.
- [x] **T6 — Qualidade Backend & Documentação:** Testes unitários, PITest `>= 80%`, `TopologyControlPlaneIT` + `KieEngineRuntimeHeartbeatIT` (Testcontainers MongoDB 8 + Kafka 4.2.2 validando não-colisão `NATIVE` vs `APACHE_KIE_DMN` com mesmo `engineKey`), atualizar `contratos-rest-control-plane.md`, `contratos-rest-kie-engine-runtime.md`, READMEs, `CHANGELOG.md`, `EP-003`, `estado-sessao.md` e promover `RN-016` para `ativa`.

---

## Camada 3 — Qualidade e Casos de Teste BDD (`garantir-qualidade`)

### 3.1 Cenários BDD (Gherkin)

```gherkin
Funcionalidade: Heartbeat de instâncias Apache KIE e topologia dedicada no Portal

  Cenário: CT-01 - Emissão periódica e pós-reload de heartbeat no kie-engine-runtime (RN-016)
    Dado que uma instância "kie-credito-1" do motor "credito-scorecard-dmn" está ativa na versão 1
    Quando o agendador periódico dispara ou um novo snapshot versão 2 é pré-compilado e ativado em memória
    Então um evento de heartbeat é publicado no tópico "plataforma-decisao.runtime.heartbeat.v1"
    E o evento informa "engineType=APACHE_KIE_DMN", "engineKey=credito-scorecard-dmn", "instanceId=kie-credito-1", "activeVersion" atual e "compilationTimeMs"
    E a chave de partição segue o formato "APACHE_KIE_DMN:credito-scorecard-dmn:kie-credito-1"

  Cenário: CT-02 - Autonomia síncrona preservada quando publicação de heartbeat falha (RN-008)
    Dado que o broker Kafka está temporariamente indisponível para envio de heartbeats
    Quando o serviço de emissão de heartbeat tenta publicar a presença da instância "kie-credito-1"
    Então a falha é registrada apenas em log de aviso (WARN) sem lançar exceção
    E as requisições síncronas de avaliação continuam respondendo "200 OK"

  Cenário: CT-03 - Retrocompatibilidade para heartbeats legados sem engineType e rejeição DLT de valor inválido
    Dado que o Control Plane consome eventos de heartbeat do tópico "plataforma-decisao.runtime.heartbeat.v1"
    Quando recebe um evento sem o campo "engineType"
    Então o evento é classificado automaticamente como "NATIVE" e persistido normalmente
    Quando recebe um evento com "engineType=TIPO_DESCONHECIDO"
    Então o evento é encaminhado imediatamente ao Dead Letter Topic "plataforma-decisao.runtime.heartbeat.v1-dlt"

  Cenário: CT-04 - Não colisão entre motores homônimos NATIVE e APACHE_KIE_DMN (RN-016)
    Dado que existe um motor nativo "motor-comum" e um motor DMN "motor-comum" cadastrados em coleções distintas
    E ambos possuem uma instância com instanceId "replica-1" emitindo heartbeat
    Quando o Control Plane armazena os dois heartbeats e calcula a topologia
    Então ambos coexistem em "runtime_instances" sob a chave composta "(engineType, engineKey, instanceId)"
    E a consulta "GET /api/v1/engines/motor-comum/instances" retorna apenas a instância "NATIVE"
    E a consulta "GET /api/v1/kie-engines/motor-comum/instances" retorna apenas a instância "APACHE_KIE_DMN"

  Esquema do Cenário: CT-05 - Cálculo de conectividade e defasagem na topologia DMN (RN-010, RN-016)
    Dado que o motor DMN "credito-scorecard-dmn" tem versão publicada "2"
    E a instância "kie-credito-1" reportou heartbeat com versão "<versaoAtiva>" há "<atrasoSegundos>" segundos
    Quando a topologia é consultada
    Então a instância exibe status de conectividade "<conectividade>" e sincronismo "<sincronismo>"

    Exemplos:
      | versaoAtiva | atrasoSegundos | conectividade | sincronismo  |
      | 2           | 5              | ONLINE        | SYNCHRONIZED |
      | 1           | 5              | ONLINE        | OUT_OF_SYNC  |
      | 2           | 30             | ONLINE        | SYNCHRONIZED |
      | 2           | 31             | OFFLINE       | SYNCHRONIZED |

  Cenário: CT-06 - Persistência monotônica e filtro por engineType em /api/v1/topology
    Dado que existem instâncias "NATIVE" e "APACHE_KIE_DMN" registradas na topologia
    Quando um heartbeat mais antigo que o último registrado chega para a mesma instância
    Então o heartbeat atrasado é descartado sem regredir "lastHeartbeatAt" nem "activeVersion"
    Quando o consumidor consulta "GET /api/v1/topology?engineType=APACHE_KIE_DMN"
    Então apenas motores e instâncias "APACHE_KIE_DMN" são retornados

  Cenário: CT-07 - Navegação dedicada na área DMN do Portal (/kie-engines/topology e detalhe DMN)
    Dado que existem instâncias DMN online e defasadas registradas no Control Plane
    Quando o usuário acessa "/kie-engines" e navega para "Topologia DMN" ("/kie-engines/topology")
    Então o Portal exibe exclusivamente motores e instâncias "APACHE_KIE_DMN" sem misturar motores nativos
    E a página de detalhe do motor DMN exibe a seção "Instâncias DMN em Execução" com atualização manual

  Cenário: CT-08 - Filtro por tipo e badges diferenciados no painel global /topology
    Dado que a topologia global contém motores "NATIVE" e "APACHE_KIE_DMN"
    Quando o usuário acessa "/topology"
    Então cada card exibe claramente o badge "KIE DMN" ou "Nativo" e direciona "Detalhes" à área correspondente
    E o filtro "Tipo de Motor" permite restringir a visão para "Todos", "Nativo" ou "KIE DMN"

  Cenário: CT-09 - Compose multi-instância local para runtimes KIE
    Dado que a infraestrutura local compartilhada está ativa na rede "local_dev-local-net"
    Quando o arquivo "docker-compose.kie-runtimes.yml" é inspecionado ou executado
    Então define 3 containers isolados nas portas ":8091", ":8092" (credito-scorecard-dmn) e ":8093" (elegibilidade-seguro-dmn)
```

### 3.2 Matriz de Rastreabilidade

| Regra (`RN-XXX`) | Critério (`CA-XX`) | Cenário (`CT-XX`) | Camada de Teste / Verificação |
| :--- | :--- | :--- | :--- |
| `RN-016` | `CA-01` | `CT-01` | Unitário (`KieRuntimeHeartbeatTest`, `KafkaKieHeartbeatPublisherAdapterTest`, `ImmediateKieHeartbeatOnReloadHookTest`) + IT (`KieEngineRuntimeIT`) |
| `RN-008` | `CA-01` | `CT-02` | Unitário (`KieHeartbeatEmissionServiceTest`) |
| `RN-016` | `CA-02` | `CT-03` | Unitário (`HeartbeatJsonMapperTest`) + IT (`TopologyControlPlaneIT` DLT) |
| `RN-013`, `RN-016` | `CA-02`, `CA-03` | `CT-04` | Unitário (`TopologyQueryServiceTest`) + IT (`TopologyControlPlaneIT` não-colisão) |
| `RN-010`, `RN-016` | `CA-02` | `CT-05` | Unitário (`TopologyStatusCalculatorTest`) + IT (`TopologyControlPlaneIT`) |
| `RN-016` | `CA-02` | `CT-06` | IT (`TopologyControlPlaneIT` monotonicidade e filtro `engineType`) |
| `RN-013`, `RN-016` | `CA-03` | `CT-07` | Vitest (`kie-topology.page.spec.ts`, `kie-engine-detail.page.spec.ts`) + Playwright (`e2e/kie-topology.spec.ts`) |
| `RN-013`, `RN-016` | `CA-03` | `CT-08` | Vitest (`topology-dashboard.page.spec.ts`, `engine-topology-group-card.component.spec.ts`) + Playwright (`e2e/kie-topology.spec.ts`) |
| `RN-016` | `CA-04` | `CT-09` | Revisão/execução `docker compose -f Produtos/plataforma-decisao/infra/local/docker-compose.kie-runtimes.yml config` e subida real na `US-015` |

### 3.3 Alvos de Qualidade e Mutação
- **Backend Unitários & WebMvc:** `100%` passando (`0` falhas, `0` `@Disabled`).
- **PITest (`control-plane` e `kie-engine-runtime`):** `>= 80%` (meta recomendada `>= 85%`) incluindo `heartbeat.{domain,application}` e `topology.{domain,application}`.
- **Testcontainers (`mongo:8` + `apache/kafka:4.2.2`):** `TopologyControlPlaneIT` e `KieEngineRuntimeIT` `100%` verdes.
- **Frontend:** Vitest `100%` verde, `ng build` OK (bundle inicial `< 310 kB`), StrykerJS `>= 75%` nos arquivos criados/alterados da `US-014`, Playwright E2E `100%` verde.

---

## Camada 4 — Registro de Entrega e Sincronização (`escrever-documentacao`)

### 4.1 Checklist Definition of Done (DoD)
- [x] Heartbeat KIE, filtragem por `engineType` e painéis Portal/Topologia implementados
- [x] Testes unitários verdes, mutação (PITest/Stryker), Testcontainers e Playwright E2E verdes
- [x] Documentação, diagramas e Compose local sincronizados

### 4.2 Evidências e Documentos Atualizados
- **Pureza Hexagonal:** `HEXAGONAL_VIOLATIONS=0` (`decision-core`, `topology`, `kieruntime/{evaluation,heartbeat}`).
- **Backend (`.\mvnw.cmd verify -B -o` + PITest):**
  - Reactor 4 módulos: **`351/351` passando** (`0` falhas, `0` erros, `0` skips) — `decision-core` `52`, `control-plane` `198` + `20` ITs (incluindo `TopologyControlPlaneIT` com homônimos, fallback legado, filtro `engineType` e DLT), `engine-runtime` `40` + `1` IT, `kie-engine-runtime` `39` + `1` `KieEngineRuntimeIT` (validando `ImmediateKieHeartbeatOnReloadHook`).
  - PITest `control-plane`: Line Coverage **`1410/1422 (99%)`**, Mutation Score **`538/624 (86%)`** (Test strength `87%`).
  - PITest `kie-engine-runtime`: Line Coverage **`242/242 (100%)`**, Mutation Score **`87/99 (88%)`**, `0` sem cobertura (Test strength `88%`).
- **Frontend (Angular 22+):**
  - Vitest (`npm.cmd test`): **`62/62` arquivos, `151/151` testes passando** (`5.50s`).
  - Build (`npm.cmd run build`): chunk inicial **`295.05 kB`** (`81.14 kB` transfer), chunk lazy `kie-topology-page` **`6.83 kB`**.
  - StrykerJS focado (`US-014` — `10` arquivos): **`86,98%`** total / **`86,98%`** cobertos (`147` mortos, `0` timeout, `22` sobreviventes, **`0` sem cobertura**, `42` erros TS filtrados) — `kie-topology.page.ts` **`100,00%`**, `topology-dashboard.page.ts` **`100,00%`**, `engine-topology-group-card.component.ts` **`100,00%`**, `topology-api.service.ts` **`100,00%`**, `kie-engine-detail.page.ts` **`88,89%`**, `instance-status-badge.component.ts` **`87,50%`**, `auto-refresh-controls.component.ts` **`85,00%`**, `topology.store.ts` **`76,06%`**.
  - Playwright E2E mock: **`15/15` passando** (`14` fluxos regressivos + `e2e/kie-topology.spec.ts`).
- **Infraestrutura Local:** [docker-compose.kie-runtimes.yml](../../infra/local/docker-compose.kie-runtimes.yml) (`:8091`, `:8092`, `:8093` na rede `local_dev-local-net`).
- **Arquivos atualizados no Projeto / Cofre:** [regras-negocio.md](../../contexto/regras-negocio.md) (`RN-016` -> `ativa`), [contratos-rest-control-plane.md](../../docs/contratos-rest-control-plane.md), [contratos-rest-kie-engine-runtime.md](../../docs/contratos-rest-kie-engine-runtime.md), [apps/backend/README.md](../../apps/backend/README.md), [apps/frontend/README.md](../../apps/frontend/README.md), [README.md](../../README.md), [CHANGELOG.md](../../CHANGELOG.md), [EP-003](../../contexto/epicos/EP-003-motor-decisao-apache-kie-dmn.md).
