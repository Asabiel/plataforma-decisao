---
id: US-016
epico: EP-004
titulo: "Exibir quantidade de execuções no último minuto por instância e por motor no Portal"
status: concluida
prioridade: media
regras_negocio: [RN-008, RN-010, RN-013, RN-016, RN-017]
adrs: [ADR-0001, ADR-0002, ADR-0003]
atualizado_em: 2026-12-24
tags: [historia, observabilidade, telemetria, heartbeat, topologia, portal, ep-004]
---

# US-016 — Exibir quantidade de execuções no último minuto por instância e por motor no Portal

> **História Evolutiva em 4 Camadas:** Consulte [quality-gates.md](../../../../vault/04-qualidade/quality-gates.md) para validar DoR e DoD.

---

## Camada 1 — Visão de Negócio (`criar-historia-negocio`)

### 1.1 Contexto e Valor de Negócio
Com as entregas anteriores, os motores isolados já executam avaliações síncronas em memória (`US-005` para motores nativos e `US-013` para Apache KIE DMN), publicam presença via heartbeat (`US-006` e `US-014`) e já passaram por testes de carga reproduzíveis (`US-008` e `US-015`, além da bateria JMeter de `2.000` requisições no `credito-corporativo-dmn`).

Entretanto, hoje o Portal Único informa apenas conectividade (`ONLINE`/`OFFLINE`) e sincronia de versão (`DEFASADA`). Ele **não mostra se o motor está de fato recebendo e processando requisições**. Para confirmar tráfego ativo após uma publicação, uma demonstração ou uma bateria de testes, o usuário precisa recorrer diretamente ao endpoint `/actuator/prometheus`.

Incorporar o indicador de **regras executadas (avaliações concluídas) no último minuto** diretamente no Portal fecha essa lacuna de observabilidade imediata, mantendo consistência entre motores nativos e DMN.

### 1.2 Narrativa da História
- **Como** Engenheiro de Plataforma / SRE (`PER-02`) e Analista de Regras de Negócio (`PER-01`)
- **Quero** visualizar no Portal Único, além do status (`ONLINE`/`OFFLINE`/`DEFASADA`), a quantidade de execuções concluídas no último minuto por instância, por motor e no resumo global
- **Para que** eu identifique imediatamente quais instâncias e motores estão processando tráfego ativo, sem precisar consultar métricas brutas fora do Portal.

### 1.3 Regras de Negócio Vinculadas
*(Todas registradas em [regras-negocio.md](../../contexto/regras-negocio.md))*
- `RN-008`: A contabilização e o envio da telemetria nunca podem bloquear, degradar ou interromper a avaliação REST síncrona do runtime.
- `RN-010`: Janela de conectividade (`ONLINE`/`OFFLINE`, padrão `30s`) e detecção de versão defasada (`DEFASADA`).
- `RN-013`: Segregação operacional entre motores `NATIVE` e `APACHE_KIE_DMN` nas áreas do Portal.
- `RN-016`: Identificação explícita de `engineType` e chave composta `(engineType, engineKey)` na topologia.
- `RN-017` *(proposta)*: Contabilização em memória em janela móvel de `60s` para avaliações síncronas concluídas (`POST /api/v1/evaluate`, excluindo Sandbox e rejeições pré-avaliação `400`/`413`/`422`/`503`), transporte via heartbeat periódico, exibição obrigatória de `0` para instâncias `OFFLINE`, somas consistentes por motor/global e ausência total de payloads de negócio (LGPD).

### 1.4 Critérios de Aceite de Negócio
- `CA-01` **Contabilização em janela móvel de `60s` nos runtimes:** Ambos os runtimes (`NATIVE` e `APACHE_KIE_DMN`) contabilizam em memória cada avaliação síncrona concluída em `POST /api/v1/evaluate` (excluindo simulações no Sandbox do Control Plane e rejeições pré-avaliação `400`/`413`/`422`/`503`), sem degradar a latência síncrona nem falhar caso o broker esteja indisponível (`RN-008`, `RN-017`).
- `CA-02` **Transporte e consolidação na topologia:** O indicador é transportado de forma retrocompatível no heartbeat periódico e disponibilizado na consulta de topologia por instância, consolidado por motor e consolidado globalmente no recorte filtrado.
- `CA-03` **Decaimento natural e zeragem para instâncias `OFFLINE`:** Após `60s` sem novas execuções o contador decai naturalmente para `0`; enquanto uma instância estiver classificada como `OFFLINE` (`RN-010`), seu valor exibido deve ser obrigatoriamente `0` (evitando exibir números congelados de antes da queda).
- `CA-04` **Visibilidade unificada nos painéis do Portal:** O indicador aparece em todos os pontos de monitoramento de instâncias:
  - Painel global (`/topology`): card de resumo global + chip por motor + coluna por instância;
  - Painel exclusivo DMN (`/kie-engines/topology`): mesmos elementos restritos a `APACHE_KIE_DMN` (`RN-013`, `RN-016`);
  - Páginas de detalhe (`/engines/:engineKey` e `/kie-engines/:engineKey`): seção de instâncias em execução.
- `CA-05` **Retrocompatibilidade total:** Instâncias em execução que ainda não enviem o novo campo e registros já armazenados sem ele continuam funcionando normalmente e exibem `0`.

### 1.5 Escopo, Fora de Escopo e Dependências
- **Inclui:**
  - Contador em janela móvel de `60s` nos runtimes nativo e Apache KIE DMN.
  - Evolução aditiva do heartbeat, da persistência e das consultas de topologia no Control Plane.
  - Exibição no painel `/topology`, `/kie-engines/topology` e nos detalhes de motores nativos e DMN.
- **Não inclui (fora de escopo desta fatia):**
  - Séries temporais históricas de horas, dias ou semanas (Prometheus/Grafana permanecem como fonte histórica).
  - Métricas de latência `p95`/`p99` no Portal ou alertas externos (e-mail/Slack/PagerDuty).
  - Contagem interna de quantas linhas individuais de uma tabela de decisão ou nós de um DRD foram disparados dentro de uma única requisição (o indicador mede avaliações concluídas em `POST /api/v1/evaluate`).
- **Dependências:** `US-006` (heartbeat e topologia base) e `US-014` (heartbeat `APACHE_KIE_DMN` e chave composta `(engineType, engineKey)`).

---

## Camada 2 — Refinamento Técnico / Engenharia de Software (`refinar-historia-tecnica`)

### 2.1 Análise de Impacto Arquitetural
- **Decisão Arquitetural:** Evolutiva sobre [ADR-0001](../../contexto/adrs/ADR-0001-arquitetura-multimodulo-control-execution-plane.md), [ADR-0002](../../contexto/adrs/ADR-0002-modelo-regras-outbox-fanout-runtime.md) e [ADR-0003](../../contexto/adrs/ADR-0003-motor-apache-kie-dmn.md) — **não requer nova ADR**. Reutiliza integralmente o fluxo de heartbeat já existente e a chave composta `(engineType, engineKey, instanceId)`.
- **Módulos e camadas impactados:**
  - **`decision-core` (100% Java 25 puro):**
    - Nova classe `com.plataformadecisao.core.observability.SlidingWindowCounter`: ring buffer circular de `60` buckets de `1` segundo (`AtomicLong epochSecond` + `LongAdder count` com rotação sincronizada apenas na virada do segundo), `Clock` injetável para testes determinísticos, complexidade `O(1)` e *lock-free* no caminho quente, alocação fixa `< 4 KB` e segura sob alta concorrência de *Virtual Threads*.
    - API pública: `void record()`, `long countLastMinute()` e `long windowSeconds()`.
  - **`engine-runtime` (`com.plataformadecisao.runtime`):**
    - `evaluation/domain/port/out/ExecutionRateTrackerPort` (novo): `recordExecution()`, `countExecutionsLastMinute()`.
    - `evaluation/adapter/out/memory/InMemoryExecutionRateTrackerAdapter` (novo): encapsula `SlidingWindowCounter(60, clock)`.
    - `evaluation/application/service/RuntimeEvaluationService`: chama `executionRateTracker.recordExecution()` **apenas após** `ruleEvaluator.evaluate(...)` concluir com sucesso (excluindo `503 ENGINE_NOT_READY`, `400`, `413` e `422 INVALID_EVALUATION_INPUT`).
    - `evaluation/domain/model/RuntimeState` e `evaluation/adapter/in/web/dto/RuntimeInfoResponse`: adicionar campo `long executionsLastMinute`.
    - `heartbeat/domain/model/RuntimeHeartbeat`, `heartbeat/application/service/HeartbeatEmissionService` e `heartbeat/adapter/out/messaging/KafkaHeartbeatPublisherAdapter.HeartbeatPayload`: incluir `long executionsLastMinute`.
  - **`kie-engine-runtime` (`com.plataformadecisao.kieruntime`):**
    - `evaluation/domain/port/out/KieExecutionRateTrackerPort` (novo) + `evaluation/adapter/out/memory/InMemoryKieExecutionRateTrackerAdapter` (novo) reutilizando `SlidingWindowCounter`.
    - `evaluation/application/service/KieRuntimeEvaluationService`: chama `executionRateTracker.recordExecution()` **apenas após** `evaluatorPort.evaluate(...)` concluir (excluindo `503 ENGINE_NOT_READY`, `400 VALIDATION_ERROR` e `413`).
    - `evaluation/domain/model/KieRuntimeState` e `evaluation/adapter/in/web/dto/KieRuntimeInfoResponse`: adicionar campo `long executionsLastMinute`.
    - `heartbeat/domain/model/KieRuntimeHeartbeat`, `heartbeat/application/service/KieHeartbeatEmissionService` e `heartbeat/adapter/out/messaging/KafkaKieHeartbeatPublisherAdapter.KieHeartbeatPayload`: incluir `long executionsLastMinute`.
  - **`control-plane` (`com.plataformadecisao.controlplane.topology`):**
    - `domain/model/`: adicionar `long executionsLastMinute` em `RuntimeInstanceRecord`, `InstanceTopologyView`, `totalExecutionsLastMinute` em `EngineTopologySummary` e `TopologySnapshot`.
    - `domain/port/in/RecordHeartbeatUseCase.RecordHeartbeatCommand`: adicionar `long executionsLastMinute`.
    - `domain/service/TopologyStatusCalculator.toView(...)`: se `connectivity == ConnectivityStatus.OFFLINE`, retornar `0L`; se `ONLINE`, retornar `Math.max(0L, record.executionsLastMinute())`.
    - `application/service/TopologyQueryService`: calcular `totalExecutionsLastMinute` por motor (soma das instâncias retornadas no grupo) e no `TopologySnapshot` global (soma do recorte filtrado).
    - `adapter/in/messaging/HeartbeatJsonMapper`: ler campo opcional `executionsLastMinute` com default `0L` quando ausente/`null`; rejeitar com erro permanente (envio imediato à DLT) se for negativo ou de tipo inválido.
    - `adapter/out/persistence/RuntimeInstanceDocument` e `MongoRuntimeInstanceRepositoryAdapter`: persistir `executionsLastMinute` (como `Long`) no upsert monotônico e ler documentos legados sem o campo/`null` como `0L`.
    - `adapter/in/web/`: `TopologyWebMapper`, `InstanceTopologyResponse`, `EngineTopologyResponse` e `TopologyResponse` expondo `executionsLastMinute` / `totalExecutionsLastMinute`.
    - `config/TopologyBeanConfig`: registrar gauge Micrometer `plataforma_decisao_executions_last_minute` (tags: `engineType`).
  - **Frontend Angular (`apps/frontend/src/app/features/`):**
    - `topology/models/topology.model.ts`, `topology/ui/topology-summary-cards/`, `topology/ui/engine-topology-group-card/`, `engines/pages/engine-detail/`, `kie-engines/pages/kie-engine-detail/` e `e2e/support/mock-engines-api.ts`.

### 2.2 Contratos REST (OpenAPI)

Todos os contratos são estritamente **aditivos (`BACKWARD-compatible`)** — nenhuma rota existente muda assinatura nem retorna novos códigos de erro para consumidores atuais.

| Método e Rota | Serviço | Alteração no Response (`200 OK`) | Erros (`ProblemDetail`) | Idempotência |
| :--- | :--- | :--- | :--- | :--- |
| `GET /api/v1/topology` | `control-plane` | Adiciona `totalExecutionsLastMinute` na raiz e em cada item de `engines[]`, e `executionsLastMinute` em cada item de `instances[]`. | Inalterados (`400`, `422`) | Sim (`GET`) |
| `GET /api/v1/engines/{engineKey}/instances` | `control-plane` | Adiciona `totalExecutionsLastMinute` no grupo `NATIVE` e `executionsLastMinute` em cada instância. | Inalterados (`404`, `422`) | Sim (`GET`) |
| `GET /api/v1/kie-engines/{engineKey}/instances` | `control-plane` | Adiciona `totalExecutionsLastMinute` no grupo `APACHE_KIE_DMN` e `executionsLastMinute` em cada instância. | Inalterados (`404`, `422`) | Sim (`GET`) |
| `GET /api/v1/runtime/info` | `engine-runtime` e `kie-engine-runtime` | Adiciona `executionsLastMinute` (`long >= 0`) para diagnóstico direto na instância. | Inalterados | Sim (`GET`) |

**Exemplo de Resposta JSON (`GET /api/v1/topology?engineType=APACHE_KIE_DMN`):**

```json
{
  "evaluatedAt": "2026-12-24T20:45:00Z",
  "heartbeatTimeoutSeconds": 30,
  "totalEngines": 1,
  "totalOnlineInstances": 1,
  "totalOfflineInstances": 0,
  "totalOutOfSyncInstances": 0,
  "totalExecutionsLastMinute": 2000,
  "engines": [
    {
      "engineType": "APACHE_KIE_DMN",
      "engineKey": "credito-corporativo-dmn",
      "engineName": "Subscrição e Aprovação de Crédito Corporativo (DMN)",
      "registered": true,
      "latestPublishedVersion": 2,
      "onlineCount": 1,
      "offlineCount": 0,
      "outOfSyncCount": 0,
      "totalExecutionsLastMinute": 2000,
      "instances": [
        {
          "instanceId": "kie-credito-corp-1",
          "engineType": "APACHE_KIE_DMN",
          "engineKey": "credito-corporativo-dmn",
          "activeVersion": 2,
          "connectivityStatus": "ONLINE",
          "syncStatus": "SYNCHRONIZED",
          "outdated": false,
          "startedAt": "2026-12-22T01:48:29Z",
          "lastHeartbeatAt": "2026-12-24T20:44:55Z",
          "hostAddress": "Asaba-NB",
          "executionsLastMinute": 2000
        }
      ]
    }
  ]
}
```

### 2.3 Mensageria Kafka (KRaft)
- **Tópico reutilizado:** `${APP_KAFKA_TOPICS_RUNTIME_HEARTBEAT:plataforma-decisao.runtime.heartbeat.v1}` (DLT: `plataforma-decisao.runtime.heartbeat.v1-dlt`).
- **Partition Key:** inalterada (`<engineType>:<engineKey>:<instanceId>`).
- **Evolução `BACKWARD-compatible` do Payload (Envelope `1.0`):**
  - Adiciona o campo opcional `executionsLastMinute` (`long >= 0`) em `payload` tanto em `engine-runtime` quanto em `kie-engine-runtime`.
- **Resiliência, Fallback e DLT:**
  - Campo ausente ou `null` no consumidor (`HeartbeatJsonMapper`): assume `0L` (compatibilidade com instâncias antigas).
  - Valor negativo (`< 0`) ou tipo incompatível (ex.: string não numérica): lança `HeartbeatDeserializationException` e encaminha imediatamente à DLT.
  - Emissão continua assíncrona ao caminho crítico de avaliação (`RN-008`), com periodicidade padrão `10s` (`HEARTBEAT_INTERVAL_MS=10000`) e disparo imediato após *hot-reload*.

### 2.4 Modelagem MongoDB (`plataforma_decisao_db`)
- **Coleção impactada:** `runtime_instances` (nenhuma nova coleção necessária).
- **Campo adicionado em `RuntimeInstanceDocument`:**
  - `executionsLastMinute`: `Long` (default `0L` na leitura de documentos legados sem o campo ou `null`).
- **Upsert monotônico:** atualizado dentro do mesmo `Update` condicional `lastHeartbeatAt <= incoming.timestamp` já existente em `MongoRuntimeInstanceRepositoryAdapter`, impedindo que heartbeats atrasados regridam o contador exibido.
- **Índices:** nenhum novo índice necessário; mantém `idx_runtime_instances_type_engine_instance_unique`, `idx_runtime_instances_type_engine_heartbeat_desc` e `idx_runtime_instances_ttl_24h`.

### 2.5 Impacto Frontend Angular 22+
- **Rotas:** nenhuma nova rota (reaproveita `/topology`, `/kie-engines/topology`, `/engines/:engineKey` e `/kie-engines/:engineKey`).
- **Models (`topology/models/topology.model.ts`):**
  - `totalExecutionsLastMinute: number` em `TopologyResponse` e `EngineTopologyResponse`.
  - `executionsLastMinute: number` em `InstanceTopologyResponse`.
- **Componentes impactados (todos `ChangeDetectionStrategy.OnPush`, sem diretivas legadas):**
  - `TopologySummaryCardsComponent`: adicionar 5º card **`Execuções (últ. 1 min)`** formatado com `DecimalPipe` (`number: '1.0-0'`) e `aria-label` descritivo.
  - `EngineTopologyGroupCardComponent`: adicionar chip **`Últ. 1 min: {{ group().totalExecutionsLastMinute | number: '1.0-0' }}`** no cabeçalho do card e nova coluna **`Execuções (1 min)`** na tabela de instâncias (alinhada à direita com `tabular-nums` / classe `.mono`).
  - `EngineDetailPageComponent` e `KieEngineDetailPageComponent`: adicionar chip resumido do motor e coluna **`Execuções (1 min)`** na tabela de instâncias em execução.
- **Mocks E2E (`apps/frontend/e2e/support/mock-engines-api.ts`):** incluir `executionsLastMinute` e `totalExecutionsLastMinute` consistentes nos cenários `ONLINE` (valores > 0) e `OFFLINE` (`0`).
- **Acessibilidade e Performance:** manter `aria-live="polite"` nos painéis com auto-refresh, contraste WCAG AA e bundle inicial `< 310 kB`.

### 2.6 Requisitos Não Funcionais (Segurança, Performance, Observabilidade)
- **Segurança & LGPD:** trafega exclusivamente um contador inteiro não-negativo; nenhum payload de entrada, saída ou dado pessoal é retido, logado ou publicado no Kafka.
- **Performance & Memória:**
  - `SlidingWindowCounter` com custo `O(1)` por avaliação (`LongAdder.increment()`), zero alocação de objetos por requisição e consumo fixo de memória `< 4 KB` por instância independente de pico de tráfego (ex.: `400+ req/s`).
  - `countLastMinute()` percorre apenas os `60` buckets em memória (~microssegundos).
- **Observabilidade:**
  - Novo gauge Micrometer `plataforma_decisao_executions_last_minute` (tag `engineType`) no Control Plane.
  - Logs existentes permanecem meta-only (`correlationId`, `engineType`, `engineKey`, `instanceId`, `activeVersion`).
- **Precisão Temporal (Atenção):** como o heartbeat é enviado a cada `10s` (padrão) e o Portal faz auto-refresh a cada `10s`, a leitura no Portal tem defasagem esperada de até `~10–20s`; o decaimento total ocorre em até `60s` + `1` ciclo de heartbeat, ou imediatamente para `0` caso a instância exceda o timeout de `30s` (`OFFLINE`).

### 2.7 Decomposição em Tarefas Técnicas
- [x] **T1 — `decision-core` (`SlidingWindowCounter`):** Implementar `com.plataformadecisao.core.observability.SlidingWindowCounter` (`60` buckets de `1s`, `Clock` injetável, thread-safe sob Virtual Threads) e testes unitários determinísticos cobrindo incremento, borda de `59s`/`60s`/`61s`, salto temporal e concorrência.
- [x] **T2 — Runtimes Isolados (`engine-runtime` e `kie-engine-runtime`):** Criar portas/adaptadores de rastreamento em memória (`ExecutionRateTrackerPort`, `KieExecutionRateTrackerPort`), integrar nos serviços de avaliação (após conclusão, excluindo rejeições `400`/`413`/`422`/`503`), evoluir `RuntimeState`/`KieRuntimeState`, `/api/v1/runtime/info` e payloads de heartbeat Kafka.
- [x] **T3 — Control Plane (`control-plane/topology/`):** Evoluir domínio (`RuntimeInstanceRecord`, `InstanceTopologyView`, `EngineTopologySummary`, `TopologySnapshot`), `TopologyStatusCalculator` (`OFFLINE => 0`), `TopologyQueryService` (somas por motor e global), `HeartbeatJsonMapper` (default `0`, negativo -> DLT), `RuntimeInstanceDocument` / `MongoRuntimeInstanceRepositoryAdapter`, `TopologyController`/DTOs e gauge Micrometer `plataforma_decisao_executions_last_minute`.
- [x] **T4 — Frontend Angular (`features/topology`, `features/engines`, `features/kie-engines`):** Atualizar `topology.model.ts`, `TopologySummaryCardsComponent`, `EngineTopologyGroupCardComponent`, `EngineDetailPageComponent`, `KieEngineDetailPageComponent` e `mock-engines-api.ts`.
- [x] **T5 — Qualidade Completa (Unitários, Mutação, Testcontainers e E2E):** Testes unitários em `decision-core`, ambos os runtimes e `control-plane`; PITest `>= 80%` nos 4 módulos; `TopologyControlPlaneIT`, `EngineRuntimeIT` e `KieEngineRuntimeIT` (Testcontainers MongoDB 8 + Kafka 4.2.2 validando campo presente, fallback legado `0`, DLT negativo e zeragem `OFFLINE`); Vitest, StrykerJS `>= 75%` e Playwright E2E (atualizando `topology.spec.ts` e `kie-topology.spec.ts`).
- [x] **T6 — Documentação & Sync:** Atualizar `contratos-rest-control-plane.md`, `contratos-rest-engine-runtime.md`, `contratos-rest-kie-engine-runtime.md`, READMEs, `CHANGELOG.md`, promover `RN-017` para `ativa`, atualizar `EP-004`, mover `US-016` para `concluidas/` e atualizar `estado-sessao.md`.

---

## Camada 3 — Qualidade e Casos de Teste BDD (`garantir-qualidade`)

### 3.1 Cenários BDD (Gherkin)

```gherkin
Funcionalidade: Exibir quantidade de execuções no último minuto por instância e por motor no Portal

  Cenário: CT-01 - Contagem em janela móvel de 60 segundos e decaimento automático (RN-017)
    Dado que o contador SlidingWindowCounter opera com janela de 60 segundos
    Quando 25 execuções são registradas no segundo t0
    Então countLastMinute() retorna 25 em t0 e em t0 + 59 segundos
    Quando o relógio avança para t0 + 60 segundos sem novas execuções
    Então countLastMinute() retorna 0 automaticamente

  Cenário: CT-02 - Exclusão de rejeições pré-avaliação e simulações Sandbox (RN-017)
    Dado que um runtime (NATIVE ou APACHE_KIE_DMN) está em execução com snapshot válido
    Quando recebe requisições inválidas rejeitadas com 400, 413, 422 ou 503
    E o analista executa simulações no Sandbox do Control Plane
    Então o contador executionsLastMinute do runtime não é incrementado
    Quando uma avaliação POST /api/v1/evaluate é concluída com sucesso
    Então executionsLastMinute é incrementado em 1 sem impactar a latência síncrona (RN-008)

  Cenário: CT-03 - Transporte no heartbeat Kafka e exposição em /api/v1/runtime/info (RN-016, RN-017)
    Dado que uma instância processou 12 avaliações nos últimos 60 segundos
    Quando emite heartbeat no tópico "plataforma-decisao.runtime.heartbeat.v1" ou responde GET /api/v1/runtime/info
    Então o payload informa "executionsLastMinute": 12 sem incluir payloads de negócio

  Cenário: CT-04 - Retrocompatibilidade para heartbeats legados e rejeição DLT de valor negativo (RN-017)
    Dado que o Control Plane consome eventos de heartbeat do tópico "plataforma-decisao.runtime.heartbeat.v1"
    Quando recebe um evento sem o campo "executionsLastMinute"
    Então o valor é normalizado para 0 e persistido normalmente
    Quando recebe um evento com "executionsLastMinute": -5
    Então o evento é rejeitado e encaminhado imediatamente ao DLT

  Cenário: CT-05 - Zeragem obrigatória para instâncias OFFLINE (RN-010, RN-017)
    Dado que uma instância reportou "executionsLastMinute": 150 há 31 segundos (acima do timeout de 30s)
    Quando a topologia é consultada
    Então a instância é classificada como OFFLINE e exibe "executionsLastMinute": 0

  Cenário: CT-06 - Consolidação por motor e global no recorte filtrado (RN-013, RN-016, RN-017)
    Dado que o motor DMN "credito-corporativo-dmn" possui 2 instâncias ONLINE reportando 120 e 80 execuções
    E um motor NATIVE possui 1 instância ONLINE reportando 50 execuções
    Quando GET /api/v1/topology é consultado sem filtro
    Então "totalExecutionsLastMinute" global é 250 e o grupo DMN soma 200
    Quando GET /api/v1/topology?engineType=APACHE_KIE_DMN é consultado
    Então "totalExecutionsLastMinute" global é 200

  Cenário: CT-07 - Exibição unificada no Portal (/topology, /kie-engines/topology e páginas de detalhe)
    Dado que existem instâncias ONLINE com execuções recentes e OFFLINE com 0 execuções
    Quando o usuário acessa "/topology", "/kie-engines/topology", "/engines/:engineKey" ou "/kie-engines/:engineKey"
    Então o Portal exibe o card global "Execuções (últ. 1 min)", o chip por motor "Últ. 1 min" e a coluna "Execuções (1 min)" por instância
```

### 3.2 Matriz de Rastreabilidade

| Regra (`RN`) | Critério (`CA`) | Caso BDD (`CT`) | Camada de Teste Automatizado |
| :--- | :--- | :--- | :--- |
| `RN-017` | `CA-01`, `CA-03` | `CT-01` | Unitário (`SlidingWindowCounterTest`) |
| `RN-008`, `RN-017` | `CA-01` | `CT-02` | Unitário (`RuntimeEvaluationServiceTest`, `KieRuntimeEvaluationServiceTest`) |
| `RN-016`, `RN-017` | `CA-02` | `CT-03` | Unitário (`KafkaHeartbeatPublisherAdapterTest`, `KafkaKieHeartbeatPublisherAdapterTest`) + IT (`EngineRuntimeIT`, `KieEngineRuntimeIT`) |
| `RN-017` | `CA-05` | `CT-04` | Unitário (`HeartbeatJsonMapperTest`) + IT (`TopologyControlPlaneIT`) |
| `RN-010`, `RN-017` | `CA-03` | `CT-05` | Unitário (`TopologyStatusCalculatorTest`) + IT (`TopologyControlPlaneIT`) |
| `RN-013`, `RN-016`, `RN-017` | `CA-02` | `CT-06` | Unitário (`TopologyQueryServiceTest`) + IT (`TopologyControlPlaneIT`) |
| `RN-013`, `RN-016`, `RN-017` | `CA-04` | `CT-07` | Vitest (`topology-summary-cards`, `engine-topology-group-card`, `topology-dashboard`, `kie-topology`, `engine-detail`, `kie-engine-detail`) + StrykerJS + Playwright E2E |

### 3.3 Alvos de Qualidade e Mutação
- **Testes Unitários:** invariantes do `SlidingWindowCounter`, exclusão de erros pré-avaliação, fallback `0`, DLT negativo e zeragem `OFFLINE`.
- **Mutação:** PITest (`>= 80%` nos 4 módulos Java) e StrykerJS (`>= 75%` nos arquivos Angular impactados).
- **Automação:** Testcontainers (`mongo:8` + `apache/kafka:4.2.2`) e Playwright E2E.

---

## Camada 4 — Registro de Entrega e Sincronização (`escrever-documentacao`)

### 4.1 Checklist Definition of Done (DoD)
- [x] Código backend/frontend implementado segundo padrões do Cofre
- [x] Testes unitários verdes e limiares de mutação (PITest/Stryker) atendidos
- [x] Testes de integração/E2E relevantes verdes
- [x] Executado e validado localmente (`rodar-projeto-local`)
- [x] `CHANGELOG.md` do projeto, contratos REST e documentos em `Produtos/plataforma-decisao/` sincronizados

### 4.2 Evidências e Documentos Atualizados
- **Comandos executados / Scores:**
  - Pureza hexagonal: `HEXAGONAL_PURITY_OK (0 forbidden imports)`.
  - Maven verify (`mongo:8` + `apache/kafka:4.2.2`): **`370/370`** (`56` `decision-core`, `201`+`20` ITs `control-plane`, `46`+`1` IT `engine-runtime`, `45`+`1` IT `kie-engine-runtime`).
  - PITest: `decision-core` **`83%`** (`250/301`, linha `95%`), `control-plane` **`85%`** (`551/652`, linha `99%`), `engine-runtime` **`80%`** (`78/98`, linha `99%`), `kie-engine-runtime` **`82%`** (`106/129`, linha `99%`).
  - Frontend: Vitest **`62/62` (`151/151`)**, `ng build` **`295.05 kB`** inicial, StrykerJS focado **`94.12%`** (`100.00%` cobertos, `16 killed`, `0 survived`), Playwright mock E2E **`15/15` (`35.1s`)**.
  - Validação ao vivo (`:8080` + `:8094` `credito-corporativo-dmn`): `25` chamadas `POST /api/v1/evaluate` -> `GET /api/v1/runtime/info` `executionsLastMinute=25` -> `GET /api/v1/topology?engineType=APACHE_KIE_DMN` `totalExecutionsLastMinute=25`, `engineTotal=25`, `instExec=25`, `status=ONLINE`; `/actuator/prometheus` `200 OK` com `plataforma_decisao_executions_last_minute`.
- **Arquivos atualizados no Projeto / Cofre:** [regras-negocio.md](../../contexto/regras-negocio.md) (`RN-017` -> `ativa`), [EP-004](../../contexto/epicos/EP-004-observabilidade-telemetria-execucao-portal.md), [contratos-rest-control-plane.md](../../docs/contratos-rest-control-plane.md), [contratos-rest-engine-runtime.md](../../docs/contratos-rest-engine-runtime.md), [contratos-rest-kie-engine-runtime.md](../../docs/contratos-rest-kie-engine-runtime.md), [CHANGELOG.md](../../CHANGELOG.md), [README.md](../../README.md), [apps/backend/README.md](../../apps/backend/README.md), [apps/frontend/README.md](../../apps/frontend/README.md) e [estado-sessao.md](../../contexto/estado-sessao.md).
