---
tipo: referencia-contrato-rest
camada: docs-produto
projeto: plataforma-decisao
status: ativo
atualizado_em: 2026-12-25
tags: [rest, openapi, asyncapi, kafka, control-plane, engines, publication, problem-detail]
---

# Referência de Contratos REST — Control Plane (`:8080`)

Documentação de referência (quadrante **Referência — Diátaxis**) dos contratos HTTP/REST expostos pelo módulo `control-plane` (`Produtos/plataforma-decisao/apps/backend/control-plane`).

- **Base URL local:** `http://localhost:8080`
- **OpenAPI 3.1 JSON (perfil `local`):** `http://localhost:8080/v3/api-docs`
- **Swagger UI (perfil `local`):** `http://localhost:8080/swagger-ui.html`
- **Healthcheck Actuator:** `http://localhost:8080/actuator/health` (grupos `liveness` e `readiness` habilitados; `server.shutdown: graceful` com `timeout-per-shutdown-phase: 30s`)
- **Métricas Prometheus:** `http://localhost:8080/actuator/prometheus` (`US-016` / `US-017`)
- **Cabeçalho de Correlação:** `X-Correlation-Id` (aceito na entrada ou gerado automaticamente pelo `CorrelationIdFilter` e refletido na resposta e nos erros `ProblemDetail`).

---

## 1. Fluxo de Cadastro e Atualização de Motores (`US-001`)

```mermaid
sequenceDiagram
    actor User as "Analista / Eng. Plataforma"
    participant UI as "Portal Angular 22.3 (:4200)"
    participant CP as "Control Plane API (:8080)"
    participant Core as "decision-core (EngineKey / EngineContract)"
    participant DB as "MongoDB 8 (plataforma_decisao_db.engines)"

    User->>UI: Preenche engineKey, nome e contrato (entrada/saída)
    UI->>CP: POST /api/v1/engines (X-Correlation-Id)
    CP->>Core: Valida EngineKey (RN-001) e EngineContract (RN-002)
    CP->>DB: existsByEngineKey / insert EngineDocument (@Version=0)
    DB-->>CP: EngineDocument persistido
    CP-->>UI: 201 Created + Location + EngineResponse
    UI-->>User: Exibe página de detalhes do motor
```

---

## 2. Endpoints de Motores (`/api/v1/engines`)

| Método | Rota | Status Sucesso | Descrição | Regras Relacionadas |
| :--- | :--- | :--- | :--- | :--- |
| `POST` | `/api/v1/engines` | `201 Created` (`Location: /api/v1/engines/{engineKey}`) | Cadastra novo motor com `engineKey` imutável e contrato inicial (`inputFields`, `outputFields`). | `RN-001`, `RN-002` |
| `GET` | `/api/v1/engines` | `200 OK` | Lista motores de forma paginada (`page`, `size` `1..100`, `sort`, `search` por `engineKey` ou `name`). | — |
| `GET` | `/api/v1/engines/{engineKey}` | `200 OK` | Retorna detalhes completos do motor e seu contrato de entrada e saída. | — |
| `PUT` | `/api/v1/engines/{engineKey}` | `200 OK` | Atualiza `name`, `description`, `inputFields` e `outputFields` mediante controle otimista (`version`). | `RN-001`, `RN-002`, `RN-011` |
| `GET` | `/api/v1/engines/{engineKey}/draft` | `200 OK` | Retorna o rascunho (`DRAFT`) ativo de Tabela de Decisão do motor (`404 DRAFT_NOT_FOUND` quando ainda não criado). | `RN-003` |
| `PUT` | `/api/v1/engines/{engineKey}/draft` | `200 OK` | Cria (`version: null`) ou atualiza (`version >= 0`) o rascunho de Tabela de Decisão do motor (`X-Actor-Id` opcional). | `RN-003`, `RN-004`, `RN-005`, `RN-012` |
| `POST` | `/api/v1/engines/{engineKey}/simulate` | `200 OK` | Executa simulação *stateless* e *read-only* no Sandbox contra `DRAFT` (padrão) ou `PUBLISHED`, retornando saída, rastro de regras e tempo em ms. | `RN-004`, `RN-005`, `RN-009`, `RN-012` |
| `POST` | `/api/v1/engines/{engineKey}/publish` | `201 Created` (`Location: .../versions/{versionNumber}`) ou `200 OK` (replay idempotente) | Congela contrato e tabela ativa em snapshot imutável, incrementa versão (`$inc`/`$max`), grava `idempotency_keys` (24h) e aciona Embedded Outbox para Kafka. Aceita `Idempotency-Key` e `X-Actor-Id`. | `RN-002`, `RN-003`, `RN-006`, `RN-007` |
| `GET` | `/api/v1/engines/{engineKey}/versions` | `200 OK` (`PagedResponse<RuleVersionSummaryResponse>`) | Lista o histórico paginado de versões publicadas em ordem decrescente (`page`, `size` `1..100`). | `RN-006` |
| `GET` | `/api/v1/engines/{engineKey}/versions/latest` | `200 OK` (`RuleSnapshotResponse` *read-only*) | Retorna o snapshot completo da maior versão publicada (usado pelo Portal e pelo bootstrap do `engine-runtime`). | `RN-006` |
| `GET` | `/api/v1/engines/{engineKey}/versions/{versionNumber}` | `200 OK` (`RuleSnapshotResponse` *read-only*) | Retorna o snapshot imutável de uma versão específica (`PUT`/`PATCH`/`DELETE` retornam `405 Method Not Allowed`). | `RN-006` |
| `GET` | `/api/v1/topology` | `200 OK` (`TopologyResponse`) | Retorna topologia consolidada por chave composta `(engineType, engineKey)` com contadores `ONLINE`/`OFFLINE`/`OUT_OF_SYNC`, `totalExecutionsLastMinute` (global e por motor), `executionsLastMinute` por instância (`0` se `OFFLINE`) e metadados opcionais `nodeName`/`podNamespace` (filtros opcionais `engineKey`, `engineType=NATIVE\|APACHE_KIE_DMN`, `status`, `syncStatus`). | `RN-010`, `RN-016`, `RN-017`, `RN-018` |
| `GET` | `/api/v1/engines/{engineKey}/instances` | `200 OK` (`EngineTopologyResponse`) | Lista as instâncias `NATIVE` registradas via heartbeat para um motor nativo cadastrado (`404 ENGINE_NOT_FOUND` se inexistente). | `RN-010`, `RN-016` |
| `GET` | `/api/v1/kie-engines/{engineKey}/instances` | `200 OK` (`EngineTopologyResponse`) | Lista as instâncias `APACHE_KIE_DMN` registradas via heartbeat para um motor DMN cadastrado (`404 KIE_ENGINE_NOT_FOUND` se inexistente). | `RN-010`, `RN-013`, `RN-016` |

### Tipos Permitidos no Contrato (`FieldType`)
- `STRING`
- `NUMBER`
- `BOOLEAN`
- `LIST`

---

## 2.1 Evento Kafka — Distribuição de Versão Publicada (`US-004`)

- **Tópico:** `plataforma-decisao.rules.published.v1`
- **Partition Key:** `engineKey` (`RN-007` — garante ordenação sequencial das versões por motor)
- **Garantias de Produtor:** `acks=all`, `enable.idempotence=true`, `retries=5`, serialização JSON via Jackson 3 (`JsonMapper`) e Embedded Outbox em `rule_snapshots` (`publicationDispatch`: `PENDING` -> `SENT` / `FAILED`) preservando sempre o mesmo `eventId`.
- **Headers Kafka (UTF-8):** `eventId`, `eventType=plataforma-decisao.rules.published`, `correlationId`, `engineKey`, `contentType=application/json`.
- **Payload Envelope (`1.0`):** `{ eventId, eventType, eventVersion, occurredAt, source: "control-plane", correlationId, aggregateId, payload: { snapshotId, engineKey, versionNumber, checksumSha256, releaseNotes, publishedBy, publishedAt, contractSnapshot, ruleDefinition } }`.

---

## 2.2 Consumidor Kafka — Topologia e Heartbeats (`US-006`)

- **Tópico consumido:** `${APP_KAFKA_TOPICS_RUNTIME_HEARTBEAT:plataforma-decisao.runtime.heartbeat.v1}` (`group.id = ${APP_TOPOLOGY_CONSUMER_GROUP_ID:plataforma-decisao.control-plane.topology}`)
- **DLT (`DefaultErrorHandler` + `DeadLetterPublishingRecoverer`):** envelopes inválidos ou com `engineKey` fora do padrão `RN-001` são encaminhados para `plataforma-decisao.runtime.heartbeat.v1-dlt` sem interromper o consumidor.
- **Persistência Monotônica (`runtime_instances`):** upsert condicional por `_id = engineType + ":" + engineKey + ":" + instanceId` aceitando atualização apenas quando `lastHeartbeatAt <= incoming.timestamp`, com índice único composto (`engineType, engineKey, instanceId`), `idx_runtime_instances_type_engine_heartbeat_desc` e TTL 24h (`idx_runtime_instances_ttl_24h` = `86400s`). Eventos/documentos legados sem `engineType` assumem `NATIVE` (`RN-016`).
- **Cálculo em tempo de leitura (`RN-010`, `RN-016`):** timeout padrão `TOPOLOGY_HEARTBEAT_TIMEOUT_SECONDS=30` (`lastHeartbeatAt >= now - 30s` -> `ONLINE`; caso contrário `OFFLINE`; divergência com `latestPublishedVersion` -> `OUT_OF_SYNC` / UI `DEFASADA`). Instâncias cujo `(engineType, engineKey)` ainda não foi cadastrado aparecem com `registered: false`.
- **Métricas Micrometer:** gauges `plataforma_decisao_instances_online`, `plataforma_decisao_instances_offline`, `plataforma_decisao_instances_out_of_sync`, `plataforma_decisao_instances_by_type` (`tags: engineType, status`) e `plataforma_decisao_executions_last_minute` (`tag: engineType`, `US-016`).
- **Ciclo de Vida e Telemetria Aditiva (`US-016`, `US-017`):** payload aceita campos opcionais `executionsLastMinute` (`>= 0`, default `0`; negativo -> DLT), `lifecycleState` (`RUNNING` default ou `SHUTDOWN`; inválido -> DLT), `nodeName` e `podNamespace`. Eventos `SHUTDOWN` executam remoção condicional monotônica (`_id == id && lastHeartbeatAt <= timestamp`) em `runtime_instances`.
- **Claim Atômico de Outbox (`US-017`):** `rule_snapshots` e `kie_snapshots` usam `publicationDispatch.claimUntil`/`claimOwner` com índices `idx_rule_snapshots_outbox_pending_claim` e `idx_kie_snapshots_outbox_pending_claim`, evitando disparo duplicado entre réplicas do `control-plane` via `findAndModify` (`lease: 30s`).

---

## 2.3 Endpoints Segregados DMN / Apache KIE (`/api/v1/kie-engines` — `US-009` a `US-012`, `ADR-0003`)

Domínio segregado dedicado exclusivamente a motores `APACHE_KIE_DMN` (`RN-013`), persistido nas coleções `kie_engines` (`idx_kie_engines_engine_key_unique`), `kie_drafts` (`idx_kie_drafts_engine_key_unique`), `kie_snapshots` (`idx_kie_snapshots_engine_version_unique`, `idx_kie_snapshots_engine_version_desc`, `idx_kie_snapshots_outbox_pending`) e `kie_idempotency_keys` (`idx_kie_idempotency_keys_ttl_24h` = `24h`) sem mistura com `engines`, `rule_drafts`, `rule_snapshots` ou `idempotency_keys`.

| Método | Rota | Status Sucesso | Descrição | Regras Relacionadas |
| :--- | :--- | :--- | :--- | :--- |
| `POST` | `/api/v1/kie-engines` | `201 Created` (`Location: /api/v1/kie-engines/{engineKey}`) | Cadastra novo motor `APACHE_KIE_DMN` com `engineKey`, `name`, `description`, `modelNamespace` (`http`/`https`/`urn`, `<= 255`) e `modelName` (`1..120`). | `RN-001`, `RN-013` |
| `GET` | `/api/v1/kie-engines` | `200 OK` (`PagedResponse<KieEngineSummaryResponse>`) | Lista motores DMN paginados (`page >= 0`, `size 1..100`, `sort=createdAt,desc\|name,asc\|engineKey,asc`, `search` por `engineKey`, `name`, `description` ou `modelName`). | `RN-013` |
| `GET` | `/api/v1/kie-engines/{engineKey}` | `200 OK` (`KieEngineResponse`) | Retorna metadados completos do motor DMN (`404 KIE_ENGINE_NOT_FOUND` se ausente). | `RN-013` |
| `PUT` | `/api/v1/kie-engines/{engineKey}` | `200 OK` (`KieEngineResponse`) | Atualiza `name`, `description`, `modelNamespace` e `modelName` preservando `engineKey` imutável, `publishedVersionSequence` e controle otimista (`version`). | `RN-013` |
| `GET` | `/api/v1/kie-engines/{engineKey}/draft` | `200 OK` (`KieDmnDraftResponse`) | Retorna o rascunho `.dmn` ativo e metadados extraídos (`modelSummary`: `modelNamespace`, `modelName`, `decisionNames`, `inputDataNames`), tamanho UTF-8 e `version` (`404 KIE_DRAFT_NOT_FOUND` se ainda não salvo). | `RN-006`, `RN-013`, `RN-014` |
| `PUT` | `/api/v1/kie-engines/{engineKey}/draft` | `200 OK` (`KieDmnDraftResponse`) | Cria (`version: null`) ou atualiza (`version >= 0`) rascunho `.dmn` validando limite de `524.288` bytes (`512 KB`), proteção anti-XXE (`<!DOCTYPE`/`<!ENTITY` bloqueados), compilação `kie-dmn-core` e ao menos `1` `<decision>` (`X-Actor-Id` opcional, default `"portal-analyst"`). | `RN-006`, `RN-013`, `RN-014` |
| `POST` | `/api/v1/kie-engines/{engineKey}/simulate` | `200 OK` (`SimulateKieDmnResponse`) | Executa simulação *stateless* e *read-only* no Sandbox DMN via `kie-dmn-core:10.2.0` (`target: DRAFT \| PUBLISHED`, `versionNumber > 0` opcional, `input` obrigatório em mapa JSON, `decisionNames` opcional). Em `target = PUBLISHED`, lê snapshots imutáveis reais via `MongoKiePublishedSnapshotReaderAdapter` (`404 KIE_SNAPSHOT_NOT_FOUND` se ausente). | `RN-006`, `RN-013`, `RN-014` |
| `POST` | `/api/v1/kie-engines/{engineKey}/publish` | `201 Created` (`Location: /api/v1/kie-engines/{engineKey}/versions/{versionNumber}`) ou `200 OK` (replay idempotente) | Revalida proteção anti-XXE, teto `512 KB` e compilação `kie-dmn-core`, calcula `checksumSha256` (`DmnSnapshotChecksum`), aloca versão sequencial via `$inc`/`$max` (`publishedVersionSequence`), grava snapshot imutável em `kie_snapshots` com Embedded Outbox e despacha evento ao Kafka (`Idempotency-Key` TTL 24h, `X-Actor-Id`, `X-Correlation-Id`). | `RN-006`, `RN-007`, `RN-013`, `RN-014` |
| `GET` | `/api/v1/kie-engines/{engineKey}/versions` | `200 OK` (`PagedResponse<KieDmnVersionSummaryResponse>`) | Lista histórico paginado decrescente de versões DMN publicadas (`page >= 0`, `1 <= size <= 100`) sem trafegar `dmnXml` na projeção tabular. | `RN-006`, `RN-013` |
| `GET` | `/api/v1/kie-engines/{engineKey}/versions/latest` | `200 OK` (`KieDmnSnapshotResponse` *read-only*) | Retorna o snapshot DMN autocontido da versão publicada mais recente (`404 KIE_SNAPSHOT_NOT_FOUND` se nenhuma publicada). | `RN-006`, `RN-013` |
| `GET` | `/api/v1/kie-engines/{engineKey}/versions/{versionNumber}` | `200 OK` (`KieDmnSnapshotResponse` *read-only*) | Retorna o snapshot DMN imutável de uma versão específica (`versionNumber >= 1`; `PUT`/`PATCH`/`DELETE` retornam `405 Method Not Allowed`). | `RN-006`, `RN-013` |

### 2.3.1 Evento Kafka — Distribuição de Snapshot DMN Publicado (`US-012`)

- **Tópico:** `${APP_KAFKA_TOPICS_KIE_RULES_PUBLISHED:plataforma-decisao.kie.rules.published.v1}`
- **Partition Key:** `engineKey` (`RN-007` — garante ordenação estrita por motor DMN)
- **Garantias de Produtor & Outbox:** `acks=all`, `enable.idempotence=true`, serialização JSON via Jackson 3 (`JsonMapper`) e Embedded Outbox na coleção `kie_snapshots` (`publicationDispatch`: `PENDING` -> `SENT` / `FAILED`) com `KieDmnPublicationOutboxScheduler` reutilizando o mesmo `eventId` em retentativas.
- **Headers Kafka (UTF-8):** `eventId`, `eventType=plataforma-decisao.kie.rules.published`, `engineType=APACHE_KIE_DMN`, `correlationId`, `engineKey`, `contentType=application/json`.
- **Payload Envelope (`1.0`):** `{ eventId, eventType, eventVersion, occurredAt, source: "control-plane", correlationId, aggregateId, payload: { snapshotId, engineKey, engineType: "APACHE_KIE_DMN", versionNumber, dmnXml, modelSummary, xmlSizeBytes, checksumSha256, releaseNotes, publishedBy, publishedAt } }`.
- **Actuator Health (`kieDmn`):** `/actuator/health` reporta componente `kieDmn` (`UP`, `engineType: APACHE_KIE_DMN`, `kieVersion: 10.2.0`) via `KieDmnRuntimeProbeAdapter` embarcado (sem starters Kogito Spring Boot 3.x).

---

## 3. Catálogo de Erros (`ProblemDetail` — RFC 9457)

Todas as respostas de erro utilizam `Content-Type: application/problem+json` com as extensões `code`, `correlationId`, `timestamp` (UTC ISO-8601) e `errors` (`[{ field, message }]`).

| Status HTTP | `code` | Gatilho |
| :--- | :--- | :--- |
| `400 Bad Request` | `VALIDATION_ERROR` | Falha de Bean Validation, JSON malformado, `FieldType` inválido, `expectedDraftVersion < 0`, `versionNumber <= 0`, `dmnXml` vazio ou paginação fora de `page >= 0`, `1 <= size <= 100`. |
| `400 Bad Request` | `INVALID_KIE_ENGINE_METADATA` | Metadados de motor DMN inválidos (`modelNamespace` fora de URI `http`/`https`/`urn`, espaços, comprimentos fora do limite ou `sort` inválido em `/kie-engines`). |
| `400 Bad Request` | `DMN_PAYLOAD_TOO_LARGE` | Payload XML DMN em `/kie-engines/{engineKey}/draft` excede `524.288` bytes (`512 KB`) em UTF-8 (`RN-014`). |
| `400 Bad Request` | `DMN_SECURITY_VIOLATION` | XML DMN contém declarações `<!DOCTYPE`, `<!ENTITY` ou falha nas diretivas anti-XXE do parser XML endurecido (`RN-014`). |
| `404 Not Found` | `ENGINE_NOT_FOUND` | `engineKey` informado em `/engines/{engineKey}`, `/draft`, `/simulate`, `/publish` ou `/versions*` não existe. |
| `404 Not Found` | `KIE_ENGINE_NOT_FOUND` | `engineKey` informado em `/kie-engines/{engineKey}`, `/draft`, `/simulate`, `/publish` ou `/versions*` não existe na coleção `kie_engines`. |
| `404 Not Found` | `DRAFT_NOT_FOUND` | O motor existe, mas ainda não possui rascunho de Tabela de Decisão salvo (`GET /draft`, `POST /publish` ou simulação em `DRAFT`). |
| `404 Not Found` | `KIE_DRAFT_NOT_FOUND` | O motor DMN existe, mas ainda não possui rascunho `.dmn` salvo na coleção `kie_drafts` (`GET /draft`, `POST /publish` ou `POST /simulate` em `DRAFT`). |
| `404 Not Found` | `KIE_SNAPSHOT_NOT_FOUND` | Motor DMN sem versão publicada (`/versions/latest`, `target = PUBLISHED`) ou `versionNumber` inexistente (`/versions/{versionNumber}`). |
| `404 Not Found` | `SNAPSHOT_NOT_FOUND` | Motor sem versão publicada (`/versions/latest`, `/simulate` em `PUBLISHED`) ou `versionNumber` inexistente. |
| `405 Method Not Allowed` | `METHOD_NOT_ALLOWED` | Tentativa de enviar `PUT`, `PATCH` ou `DELETE` para `/api/v1/engines/{engineKey}/versions/{versionNumber}` ou `/api/v1/kie-engines/{engineKey}/versions/{versionNumber}` (`RN-006`). |
| `409 Conflict` | `RN-001` | Tentativa de cadastrar `engineKey` já existente na coleção `engines` (`idx_engines_engine_key_unique`). |
| `409 Conflict` | `KIE_ENGINE_ALREADY_EXISTS` | Tentativa de cadastrar `engineKey` já existente na coleção `kie_engines` (`idx_kie_engines_engine_key_unique`). |
| `409 Conflict` | `OPTIMISTIC_LOCK_CONFLICT` | `version` no `PUT` ou `expectedDraftVersion` no `POST /publish` diverge da `@Version` atual no MongoDB. |
| `409 Conflict` | `KIE_ENGINE_CONCURRENCY_CONFLICT` | `version` enviada no `PUT /api/v1/kie-engines/{engineKey}` diverge da `@Version` atual em `kie_engines`. |
| `409 Conflict` | `KIE_DRAFT_CONCURRENCY_CONFLICT` | `version` no `PUT /draft` ou `expectedDraftVersion` no `POST /publish` em `/kie-engines/{engineKey}` diverge da `@Version` atual em `kie_drafts`. |
| `409 Conflict` | `IDEMPOTENCY_CONFLICT` | Mesma `Idempotency-Key` reutilizada no `POST /publish` (`/engines` ou `/kie-engines`) com `expectedDraftVersion` ou `releaseNotes` diferente. |
| `409 Conflict` | `RN-011` | Alteração de contrato remove ou muda o `FieldType` de campo referenciado por rascunho (`DRAFT`) ativo (`DraftEngineContractCompatibilityAdapter`). |
| `422 Unprocessable Entity` | `RN-001` | `engineKey` fora do padrão `kebab-case` (`^[a-z0-9]+(?:-[a-z0-9]+)*$`) ou tamanho fora de `3..64`. |
| `422 Unprocessable Entity` | `RN-002` | Lista `inputFields` ou `outputFields` vazia (`< 1`) ou acima do limite (`> 50`). |
| `422 Unprocessable Entity` | `RN-003` | Condição ou saída da Tabela de Decisão referencia campo inexistente no `EngineContract` atual do motor. |
| `422 Unprocessable Entity` | `RN-006` | Tentativa de publicar rascunho sem ao menos `1` regra válida e habilitada (`enabled = true`). |
| `422 Unprocessable Entity` | `INVALID_DMN_MODEL` | XML DMN malformado, ausência de elementos `<decision>` ou erro de compilação DMN/FEEL no `kie-dmn-core` (`RN-014`). |
| `422 Unprocessable Entity` | `DUPLICATE_CONTRACT_FIELD` | Nomes de campos duplicados (*case-insensitive*) na mesma lista de entrada ou de saída. |
| `422 Unprocessable Entity` | `INVALID_CONTRACT_FIELD` | Nome de campo fora do padrão `^[a-zA-Z][a-zA-Z0-9_]{0,63}$` ou descrição acima de `255` caracteres. |
| `422 Unprocessable Entity` | `INVALID_OPERATOR_FOR_TYPE` | Operador incompatível com o `FieldType` do campo na condição (`RN-012`). |
| `422 Unprocessable Entity` | `INVALID_CONDITION_VALUE` | Valor da condição incompatível com o `FieldType`, lista vazia ou acima de `100` itens em `IN` (`RN-012`). |
| `422 Unprocessable Entity` | `INVALID_OUTPUT_VALUE` | Linha sem nenhum campo de saída (`RN-004`) ou valor de saída incompatível com o `FieldType` declarado (`RN-012`). |
| `422 Unprocessable Entity` | `INVALID_RULE_DEFINITION` | Mais de `1` linha fallback (`RN-004`), `rule.id` duplicado, `priority < 0`, excesso de regras (`> 500`) ou condições (`> 20`). |
| `422 Unprocessable Entity` | `INVALID_EVALUATION_INPUT` | Payload `input` na simulação omite campo obrigatório do contrato ou envia valor com tipo incompatível com `FieldType` (`RN-012`). |

---

## 4. Governança e Qualidade da Mudança (Onda 1 — `EP-006`)

### 4.1 Políticas por Motor (campos opcionais no topo de `PUT /engines/{engineKey}` e `PUT /kie-engines/{engineKey}`)

```json
{
  "staticAnalysisPolicy": { "blockOnErrors": false },
  "regressionGatePolicy": { "enabled": false },
  "governancePolicy": { "fourEyesRequired": false }
}
```

Todas as políticas possuem valor padrão `false` (retrocompatível).

### 4.2 Endpoints Onda 1 (`US-018` a `US-021`)

| Método | Caminho | Retorno | Descrição |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/v1/{engines\|kie-engines}/{engineKey}/versions/diff?from={ref}&to={ref}` | `200 OK` | Diff estrutural (`NATIVE` por contrato/regras; `APACHE_KIE_DMN` por decisões/entradas + diff unificado XML). Aceita número de versão ou `DRAFT`. |
| `POST` | `/api/v1/{engines\|kie-engines}/{engineKey}/versions/{versionNumber}/rollback` | `201`, `200`, `202` | Rollback imutável `vN+1` com mesmo `checksumSha256` e `rollbackOfVersion = vK`. Requer `{ "reason": "...", "expectedLatestVersion": N }`. Retorna `202 Accepted` se `fourEyesRequired = true`. |
| `POST` | `/api/v1/{engines\|kie-engines}/{engineKey}/draft/analyze` | `200 OK` | Análise estática de `GAP`, `OVERLAP`, `UNREACHABLE_RULE`, `REDUNDANT_CONDITION` e `ANALYSIS_TRUNCATED` (aceita override opcional do rascunho). |
| `GET/POST/PUT/DELETE` | `/api/v1/{engines\|kie-engines}/{engineKey}/scenarios[/{scenarioId}]` | `200`/`201`/`204` | CRUD de cenários de regressão versionados (`@Version`). |
| `POST` | `/api/v1/{engines\|kie-engines}/{engineKey}/scenarios/import` | `200 OK` | Importação `multipart/form-data` (`.json`, `.csv` e `.scesim` anti-XXE em KIE DMN). |
| `GET` | `/api/v1/{engines\|kie-engines}/{engineKey}/scenarios/export?format={json\|csv}` | `200 OK` | Exportação da suíte cadastrada. |
| `POST` | `/api/v1/{engines\|kie-engines}/{engineKey}/scenarios/run` | `200 OK` | Execução em lote contra `DRAFT` ou `PUBLISHED` retornando `PASSED`/`FAILED` e divergências por campo. |
| `GET` | `/api/v1/{engines\|kie-engines}/{engineKey}/scenarios/runs` | `200 OK` | Histórico paginado das execuções da suíte. |
| `GET` | `/api/v1/auth/config` | `200 OK` | Configuração pública de autenticação (`securityEnabled`, `issuerUri`, `clientId`). |
| `GET` | `/api/v1/auth/me` | `200` / `401` | Identidade e papéis RBAC do principal atual (ignora `X-Actor-Id` quando `app.security.enabled=true`). |
| `GET` | `/api/v1/change-requests[/{id}]` | `200 OK` | Listagem paginada e detalhe de solicitações de mudança 4-olhos. |
| `POST` | `/api/v1/change-requests/{id}/approve` | `200` / `403` / `409` | Aprova e executa a mudança (`APPROVER`/`ADMIN`, distinto do solicitante). |
| `POST` | `/api/v1/change-requests/{id}/reject` | `200` / `403` | Rejeita com justificativa obrigatória (`reason`). |
| `POST` | `/api/v1/change-requests/{id}/cancel` | `200` / `403` | Cancela solicitação pendente (solicitante ou `ADMIN`). |

### 4.3 Novos Códigos de Erro (`ProblemDetail`) da Onda 1

| Status HTTP | `code` | Gatilho |
| :--- | :--- | :--- |
| `401 Unauthorized` | — | Ausência/invalidade de token JWT quando `app.security.enabled=true`. |
| `403 Forbidden` | `FORBIDDEN` | Papel RBAC insuficiente para a rota/ação. |
| `403 Forbidden` | `SELF_APPROVAL_FORBIDDEN` | Tentativa de autoaprovação (`approverId == requesterId`, `RN-022`). |
| `404 Not Found` | `SCENARIO_NOT_FOUND` / `CHANGE_REQUEST_NOT_FOUND` | Cenário ou solicitação inexistente. |
| `409 Conflict` | `DUPLICATE_SCENARIO_NAME` | Nome de cenário já existente no mesmo motor. |
| `409 Conflict` | `CHANGE_REQUEST_STALE` | Rascunho/versão/checksum alterado desde a abertura da solicitação. |
| `409 Conflict` | `INVALID_STATE` | Tentativa de aprovar/rejeitar/cancelar solicitação que não está `PENDING_APPROVAL`. |
| `413 Content Too Large` | `SCENARIO_PAYLOAD_TOO_LARGE` | Arquivo `.json`/`.csv`/`.scesim` acima do limite permitido. |
| `422 Unprocessable Entity` | `ROLLBACK_SAME_VERSION` | Rollback tentando restaurar a versão já ativa (`RN-019`). |
| `422 Unprocessable Entity` | `STATIC_ANALYSIS_BLOCKED` | Publicação bloqueada por achados `ERROR` com `blockOnErrors=true` (`RN-020`). |
| `422 Unprocessable Entity` | `REGRESSION_GATE_FAILED` | Publicação bloqueada por ausência, falha ou defasagem da suíte com `regressionGatePolicy.enabled=true` (`RN-021`). |
| `422 Unprocessable Entity` | `NO_ENABLED_SCENARIOS` | Execução da suíte sem cenários habilitados. |

---

## 5. Experimentação Segura e Explicabilidade (Onda 2 — `EP-007`)

### 5.1 Política de Auditoria e flag `pii` (campos opcionais no topo de `PUT/GET /api/v1/{engines|kie-engines}/{engineKey}`)

```json
{
  "auditPolicy": {
    "enabled": true,
    "sampleRate": 1.0,
    "retentionDays": 90,
    "maskingMode": "REDACT",
    "maskedFields": ["cpf"]
  }
}
```

Campos de entrada/saída do contrato nativo (`inputFields`, `outputFields`) aceitam opcionalmente `"pii": true|false` (padrão `false`).

### 5.2 Endpoints Onda 2 (`US-022` a `US-024`)

| Método | Caminho | Retorno | Descrição |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/v1/{engines\|kie-engines}/{engineKey}/experiments/active` | `200 OK` / `204 No Content` | Retorna experimento `ACTIVE` com contadores `totalComparisons` e `divergentCount` (ou `204`). |
| `GET` | `/api/v1/{engines\|kie-engines}/{engineKey}/experiments` | `200 OK` | Histórico paginado de experimentos do motor. |
| `POST` | `/api/v1/{engines\|kie-engines}/{engineKey}/experiments` | `201 Created` / `202 Accepted` | Cria experimento `SHADOW` (`0%`) ou `SPLIT` (`1..99%`). Suporta `Idempotency-Key` e retorna `202` se `fourEyesRequired=true`. |
| `PATCH` | `/api/v1/{engines\|kie-engines}/{engineKey}/experiments/{id}` | `200 OK` | Ajusta `challengerPercentage` (`1..99%`) com controle otimista (`version`). |
| `POST` | `/api/v1/{engines\|kie-engines}/{engineKey}/experiments/{id}/promote` | `200 OK` / `202 Accepted` | Promove `Challenger` gerando snapshot imutável `vN+1` e encerrando experimento (`PROMOTED`). Suporta `Idempotency-Key` e 4-olhos. |
| `POST` | `/api/v1/{engines\|kie-engines}/{engineKey}/experiments/{id}/stop` | `200 OK` | Encerra experimento retornando 100% para `Champion` (`STOPPED`). |
| `GET` | `/api/v1/{engines\|kie-engines}/{engineKey}/experiments/{id}/divergences` | `200 OK` | Lista paginada de comparações/divergências (`onlyDivergent` opcional). |
| `POST` | `/api/v1/{engines\|kie-engines}/{engineKey}/backtests` | `202 Accepted` | Submete job *What-If* via `multipart/form-data` (`metadata` + `file` CSV/JSON `<= 20 MB` / `50.000` linhas ou `AUDIT_SAMPLE`). |
| `GET` | `/api/v1/{engines\|kie-engines}/{engineKey}/backtests` | `200 OK` | Lista paginada de jobs (filtro opcional `status`). |
| `GET` | `/api/v1/{engines\|kie-engines}/{engineKey}/backtests/{jobId}` | `200 OK` | Detalhe do job com `impactSummary` e `transitionMatrix`. |
| `POST` | `/api/v1/{engines\|kie-engines}/{engineKey}/backtests/{jobId}/cancel` | `200 OK` | Solicita cancelamento cooperativo de job `QUEUED`/`RUNNING`. |
| `GET` | `/api/v1/{engines\|kie-engines}/{engineKey}/backtests/{jobId}/divergences` | `200 OK` | Divergências paginadas com filtros opcionais `fromValue`/`toValue`. |
| `GET` | `/api/v1/{engines\|kie-engines}/{engineKey}/backtests/{jobId}/report?format={json\|csv}` | `200 OK` | Exportação agregada (sanitização contra *CSV Injection*). |
| `GET` | `/api/v1/audit/decisions` | `200 OK` | Busca paginada na trilha de auditoria (`engineType`, `engineKey`, `ruleVersion`, `variant`, `correlationId`, `matched`, `hasErrors`, `from`, `to`; janela máx. `31` dias). |
| `GET` | `/api/v1/audit/decisions/{decisionId}` | `200 OK` | Detalhe mascarado (LGPD) e `trace[]` passo a passo (`NATIVE` ou `APACHE_KIE_DMN`). |

Na resposta de topologia (`GET /api/v1/topology` e `/instances`), cada grupo de motor inclui opcionalmente `activeExperiment` (`id`, `mode`, `championVersion`, `challengerVersion`, `challengerPercentage`).

### 5.3 Tópicos Kafka da Onda 2

- `plataforma-decisao.experiments.policy.v1` (DLT: `*-dlt`) — política de experimento com *claim lease* distribuído (`experiment_policies`).
- `plataforma-decisao.experiments.shadow.v1` — comparações/divergências sombra (`shadow_comparisons`, TTL `30` dias).
- `plataforma-decisao.decisions.audit.v1` (DLT: `*-dlt`) — eventos de auditoria mascarados na origem (`decision_audit_logs`, TTL dinâmico em `expiresAt`).

### 5.4 Códigos de Erro (`ProblemDetail`) da Onda 2

| Status HTTP | `code` | Gatilho |
| :--- | :--- | :--- |
| `400 Bad Request` | `INVALID_AUDIT_QUERY` | Janela de datas `> 31` dias ou parâmetros inválidos em `/audit/decisions`. |
| `404 Not Found` | `AUDIT_RECORD_NOT_FOUND` / `EXPERIMENT_NOT_FOUND` / `BACKTEST_NOT_FOUND` | Registro inexistente ou pertencente a outro motor. |
| `409 Conflict` | `EXPERIMENT_ALREADY_ACTIVE` | Tentativa de criar segundo experimento ativo no mesmo motor (`RN-023`). |
| `409 Conflict` | `ACTIVE_EXPERIMENT_CONFLICT` | Publicação ou rollback direto bloqueado enquanto há experimento ativo. |
| `409 Conflict` | `EXPERIMENT_CONCURRENCY_CONFLICT` | Conflito otimista de `version` ao ajustar percentual do experimento. |
| `409 Conflict` | `INVALID_STATE` / `JOB_NOT_COMPLETED` | Transição inválida em experimento/backtest ou export antes da conclusão. |
| `409 Conflict` | `IDEMPOTENCY_CONFLICT` | Reuso conflitante de `Idempotency-Key` em operação de experimento. |
| `413 Content Too Large` | `BACKTEST_FILE_TOO_LARGE` | Upload excede `20 MB` (`MaxUploadSizeExceededException` ou streaming `RN-024`). |
| `422 Unprocessable Entity` | `INVALID_AUDIT_POLICY` / `INVALID_EXPERIMENT_CONFIG` / `INVALID_BACKTEST_CONFIG` / `BACKTEST_ROW_LIMIT_EXCEEDED` | Política, experimento ou lote fora dos limites permitidos (`> 50.000` linhas, `SPLIT` fora de `1..99%`, etc.). |

---

## 6. Escala, Decision Analytics & Conectores (Onda 3 — `EP-008`)

### 6.1 Política `driftPolicy` (campo opcional no topo de `PUT/GET /api/v1/{engines|kie-engines}/{engineKey}`)

```json
{
  "driftPolicy": {
    "enabled": true,
    "primaryOutputField": "decision",
    "baselineWindowHours": 24,
    "currentWindowHours": 1,
    "maxDeltaPercent": 15.0,
    "minSamples": 100,
    "deadRuleWindowDays": 30
  }
}
```
> Validação PII: se `primaryOutputField` apontar para campo marcado com `pii = true` no contrato ou presente em `auditPolicy.maskedFields`, retorna `422 INVALID_DRIFT_POLICY`.

### 6.2 Endpoints Onda 3 (`US-026` e `US-027`)

| Método | Caminho | Retorno | Descrição |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/v1/{engines\|kie-engines}/{engineKey}/analytics/summary?window={1h\|24h\|7d\|30d}&ruleVersion?` | `200 OK` | Métricas produtivas (excluindo `SHADOW` do total), `sampled`, latência média e distribuição categórica com teto `CardinalityCap = 50` (`__OTHER__`). |
| `GET` | `/api/v1/{engines\|kie-engines}/{engineKey}/analytics/rule-hit-rate?window=...&ruleVersion?` | `200 OK` | Hit-rate percentual por regra/decisão (`dead = true` quando `0` disparos). |
| `GET` | `/api/v1/{engines\|kie-engines}/{engineKey}/analytics/dead-rules?days?` | `200 OK` | Lista regras habilitadas da versão publicada sem disparo na janela (`lastMatchedAt` quando existir). |
| `GET` | `/api/v1/{engines\|kie-engines}/{engineKey}/analytics/drift-alerts?status?` | `200 OK` | Lista paginada de alertas de *decision drift* (`OPEN`/`ACKNOWLEDGED`/`RESOLVED`). |
| `POST` | `/api/v1/{engines\|kie-engines}/{engineKey}/analytics/drift-alerts/{alertId}/acknowledge` | `200 OK` | Reconhece alerta `OPEN` -> `ACKNOWLEDGED` (`409 INVALID_STATE` se não estiver aberto). |
| `POST` | `/api/v1/connectors` | `201 Created` | Cadastra conector HTTP/REST (`secretEnvVarName` somente por referência; validação anti-SSRF obrigatória). |
| `GET` | `/api/v1/connectors?page&size&search?` | `200 OK` | Lista paginada de conectores cadastrados. |
| `GET` | `/api/v1/connectors/{connectorKey}` | `200 OK` | Consulta conector por chave. |
| `PUT` | `/api/v1/connectors/{connectorKey}` | `200 OK` | Atualiza conector com controle otimista (`version`) e incrementa `configVersion`. |
| `DELETE` | `/api/v1/connectors/{connectorKey}` | `204 No Content` | Remove conector (`409 CONNECTOR_IN_USE` se vinculado a algum motor). |
| `POST` | `/api/v1/connectors/{connectorKey}/test` | `200 OK` | Sonda controlada de conectividade (`Redirect.NEVER`, DNS anti-SSRF, timeout rígido). |
| `GET` / `PUT` | `/api/v1/{engines\|kie-engines}/{engineKey}/connectors` | `200 OK` | Consulta ou substitui vínculos de conectores do motor (valida campos destino `RN-003` em motores nativos). |

### 6.3 Tópicos Kafka & Coleções MongoDB da Onda 3
- **Consumer Group analítico próprio:** `plataforma-decisao.control-plane.analytics` lendo `plataforma-decisao.decisions.audit.v1` com deduplicação em `analytics_processed_events` (TTL `24h`).
- **Novo tópico de conectores:** `plataforma-decisao.connectors.updated.v1` (via `ConnectorOutboxScheduler`).
- **Coleções MongoDB:** `decision_analytics_rollups` (TTL `180` dias), `analytics_processed_events` (TTL `24h`), `drift_alerts`, `data_connectors`.

### 6.4 Códigos de Erro (`ProblemDetail`) da Onda 3

| Status HTTP | `code` | Gatilho |
| :--- | :--- | :--- |
| `400 Bad Request` | `INVALID_ANALYTICS_QUERY` | Janela inválida ou `days` fora de `1..365`. |
| `404 Not Found` | `DRIFT_ALERT_NOT_FOUND` / `CONNECTOR_NOT_FOUND` | Alerta ou conector inexistente. |
| `409 Conflict` | `CONNECTOR_ALREADY_EXISTS` / `CONNECTOR_IN_USE` / `OPTIMISTIC_LOCK_CONFLICT` / `INVALID_STATE` | Duplicidade, conector em uso por motor, versão desatualizada ou transição inválida. |
| `422 Unprocessable Entity` | `INVALID_DRIFT_POLICY` / `SSRF_POLICY_VIOLATION` / `INVALID_CONNECTOR` / `INVALID_BINDING` | Campo PII em `driftPolicy`, URL fora da allowlist/IP reservado, segredo fora do padrão env var ou vínculo violando `RN-003`. |

---

## 7. Decision Intelligence Híbrida & Ciclo Multi-Ambiente (Onda 4 — `EP-009`)

### 7.1 Cabeçalhos Transversais
- `X-Tenant-Id`: identifica o tenant lógico (default `"default"` quando omitido em modo local; validado *fail-closed* contra claims JWT quando `app.security.enabled=true` -> `403 TENANT_ACCESS_DENIED`).
- `X-Hub-Signature-256`: assinatura hexadecimal `sha256=<hex>` verificada em tempo constante no webhook GitOps (`401 INVALID_WEBHOOK_SIGNATURE`).
- `Idempotency-Key`: idempotência opcional em `POST /api/v1/promotions/import` e uploads de versão ML.

### 7.2 Endpoints Onda 4 (`US-028`, `US-029` e `US-030`)

| Método | Caminho | Retorno | Descrição |
| :--- | :--- | :--- | :--- |
| `POST` | `/api/v1/ml-models` | `201 Created` | Cadastra modelo ML (`modelKey` kebab-case, `format`: `PMML` \| `ONNX`). |
| `GET` | `/api/v1/ml-models` | `200 OK` | Lista modelos ML do tenant atual. |
| `GET` | `/api/v1/ml-models/{modelKey}` | `200 OK` | Consulta metadados de modelo ML. |
| `POST` | `/api/v1/ml-models/{modelKey}/versions` | `201 Created` | Upload multipart (`<= 50 MB`) para GridFS com validação anti-XXE/Protobuf, SHA-256 e outbox Kafka. |
| `GET` | `/api/v1/ml-models/{modelKey}/versions` | `200 OK` | Lista versões imutáveis do modelo ML. |
| `GET` | `/api/v1/ml-models/{modelKey}/versions/{version}/artifact` | `200 OK` | Download binário do artefato com verificação SHA-256. |
| `DELETE` | `/api/v1/ml-models/{modelKey}` | `200 OK` | Deprecia modelo sem vínculos ativos (`409 ML_MODEL_IN_USE` caso vinculado). |
| `GET` / `PUT` | `/api/v1/{engines\|kie-engines}/{engineKey}/ml-bindings` | `200 OK` | Consulta ou substitui vínculos ML (`PMML` restrito a `APACHE_KIE_DMN`). |
| `POST` | `/api/v1/{engines\|kie-engines}/{engineKey}/ai/generate-draft` | `200 OK` | Sugere rascunho `DRAFT` sanitizado (sem PII) e validado deterministicamente (`RN-030`). |
| `POST` | `/api/v1/{engines\|kie-engines}/{engineKey}/ai/generate-scenarios` | `200 OK` | Sugere cenários de regressão sem gravar automaticamente. |
| `GET` | `/api/v1/ai/audit?engineKey&page&size` | `200 OK` | Lista trilha sanitizada de autoria IA (`ai_authoring_audit`, TTL `180d`). |
| `POST` | `/api/v1/{engines\|kie-engines}/{engineKey}/sandbox/counterfactual` | `200 OK` | Análise contrafactual determinística *read-only* (`CounterfactualSolver`). |
| `GET` / `POST` | `/api/v1/tenants` | `200 OK` / `201 Created` | Lista ou cadastra tenants lógicos (`ADMIN`). |
| `GET` | `/api/v1/tenants/{tenantId}` | `200 OK` | Consulta tenant por ID. |
| `PATCH` | `/api/v1/tenants/{tenantId}` | `200 OK` | Ativa ou desativa tenant (proibido desativar `"default"`). |
| `POST` | `/api/v1/{engines\|kie-engines}/{engineKey}/versions/{versionNumber}/export-bundle` | `200 OK` | Exporta pacote assinado (`Ed25519` ou `HMAC-SHA256` + `checksumSha256`). |
| `POST` | `/api/v1/promotions/import` | `201 Created` / `202 Accepted` | Verifica assinatura, checksum e dependências; importa como `DRAFT` ou abre `ChangeRequest` (`PROMOTE_BUNDLE`) se 4-olhos ativo. |
| `GET` | `/api/v1/promotions/history?engineKey&page&size` | `200 OK` | Lista histórico de promoções do tenant. |
| `GET` / `PUT` | `/api/v1/gitops/configs/{tenantId}` | `200 OK` | Consulta ou salva config GitOps (`ADMIN`, apenas nome da env var do segredo + anti-SSRF). |
| `GET` | `/api/v1/gitops/sync-runs?limit=20` | `200 OK` | Lista histórico de sincronizações GitOps do tenant atual. |
| `POST` | `/api/v1/gitops/webhooks/{configId}` | `202 Accepted` | Recebe webhook GitOps com HMAC constant-time e idempotência por `commitSha` (`DRAFT`/`ChangeRequest`). |

### 7.3 Tópicos Kafka & Coleções MongoDB da Onda 4
- **Novo tópico ML:** `plataforma-decisao.ml.models.published.v1` (metadados leves + `checksumSha256`, sem binário).
- **Coleções MongoDB:** `tenants`, `ml_models`, `ml_model_versions`, `ml_model_outbox`, `ml_bindings`, `ai_authoring_audit` (TTL `180d`), `promotion_bundles`, `gitops_sync_configs`, `gitops_sync_runs` + GridFS `ml_artifacts.*`.
- **Migração retrocompatível:** `DefaultTenantMigrationRunner` cria tenant `"default"` e backfilla `tenantId="default"` com índices compostos únicos nas coleções legadas.

### 7.4 Códigos de Erro (`ProblemDetail`) da Onda 4

| Status HTTP | `code` | Gatilho |
| :--- | :--- | :--- |
| `401 Unauthorized` | `INVALID_WEBHOOK_SIGNATURE` | Assinatura HMAC-SHA256 ausente ou inválida no webhook GitOps. |
| `403 Forbidden` | `TENANT_ACCESS_DENIED` | Header `X-Tenant-Id` não autorizado nas claims JWT (`fail-closed`). |
| `404 Not Found` | `ML_MODEL_NOT_FOUND` / `TENANT_NOT_FOUND` / `GITOPS_CONFIG_NOT_FOUND` / `PROMOTION_BUNDLE_NOT_FOUND` | Recurso inexistente no tenant atual. |
| `409 Conflict` | `ML_MODEL_ALREADY_EXISTS` / `ML_MODEL_IN_USE` / `TENANT_ALREADY_EXISTS` | Duplicidade ou tentativa de depreciar modelo ML vinculado. |
| `413 Content Too Large` | `MODEL_ARTIFACT_TOO_LARGE` | Artefato ML acima do limite (`50 MB`). |
| `422 Unprocessable Entity` | `INVALID_ML_ARTIFACT` / `INVALID_ML_BINDING` / `INVALID_COUNTERFACTUAL_REQUEST` / `INVALID_TENANT_ID` / `CHECKSUM_MISMATCH` / `SIGNATURE_INVALID` / `MISSING_BUNDLE_DEPENDENCY` / `INVALID_GITOPS_CONFIG` | Violação de formato/XXE, `PMML` em `NATIVE`, bundle adulterado, dependência ausente ou config GitOps inválida. |
| `429 Too Many Requests` | `AI_RATE_LIMIT_EXCEEDED` | Excedeu cota por minuto do assistente de IA. |
| `503 Service Unavailable` | `AI_PROVIDER_DISABLED` / `AI_PROVIDER_UNAVAILABLE` | Assistente IA desabilitado (`app.ai.enabled=false`) ou provedor indisponível. |
