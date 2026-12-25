---
id: US-026
epico: EP-008
titulo: "Exibir Decision Analytics (hit-rate por regra, regras mortas e alertas de drift)"
status: concluida
prioridade: media
regras_negocio: [RN-013, RN-016, RN-017, RN-025, RN-027]
adrs: [ADR-0001, ADR-0007]
atualizado_em: 2026-12-25
tags: [historia, analytics, hit-rate, regras-mortas, decision-drift, observabilidade, ep-008]
---

# US-026 — Exibir Decision Analytics (hit-rate por regra, regras mortas e alertas de drift)

> **História Evolutiva em 4 Camadas:** história em `backlog/` com Camadas 1 e 2 refinadas; aguardando Camada 3 (BDD via `garantir-qualidade`) para cumprir o DoR. Consulte [quality-gates.md](../../../../vault/04-qualidade/quality-gates.md).

---

## Camada 1 — Visão de Negócio (`criar-historia-negocio`)

### 1.1 Contexto e Valor de Negócio
Com `US-016`, o Portal exibe quantas avaliações cada motor executou no último minuto (`executionsLastMinute`). Entretanto, times de produto e risco ainda não conseguem responder perguntas essenciais de saúde de negócio: *quais regras mais disparam? Quais regras nunca disparam há meses (regras mortas)? A taxa de aprovação mudou bruscamente depois de uma publicação ou mudança de perfil de clientes (*decision drift*)?*

Inspirado em **Sparkling Logic SMARTS** e **FICO Platform**, esta história transforma os eventos já emitidos em `decisions.audit.v1` (`US-024`) em painéis acionáveis de **Decision Analytics** e **alertas de *drift***.

### 1.2 Narrativa da História
- **Como** Analista de Regras de Negócio (`PER-01`) e Aprovador de Risco e Governança (`PER-04`)
- **Quero** visualizar *hit-rate* por regra/decisão, listar regras mortas em uma janela configurável e receber alertas quando a distribuição de decisões sofrer desvio relevante (*drift*)
- **Para que** eu otimize conjuntos de regras antigos e detecte rapidamente desvios inesperados de comportamento em produção.

### 1.3 Regras de Negócio Vinculadas
*(Registradas em [regras-negocio.md](../../contexto/regras-negocio.md))*
- `RN-013`, `RN-016`: Visões segregadas e consistentes entre `NATIVE` e `APACHE_KIE_DMN`.
- `RN-017`: Complementa a telemetria operacional de `1 min` com agregação analítica de horas/dias.
- `RN-025` *(proposta)*: Consome exclusivamente metadados já mascarados do tópico `decisions.audit.v1` (zero PII).
- `RN-027` *(proposta)*: Somas de *hit-rate* consistentes com o total de avaliações da janela; regras habilitadas com `0` disparos em `deadRuleWindowDays` (padrão `30`) marcadas como mortas; alertas de *drift* exigem `minSamples` (evitando falsos alertas em baixo volume).

### 1.4 Critérios de Aceite de Negócio
- `CA-01` **Distribuição de decisões e *hit-rate* por regra:** Para período selecionado (`1h`, `24h`, `7d`, `30d`) e versão opcional, exibe total de avaliações **produtivas** (excluindo execuções `variant = SHADOW` da `US-022` para evitar dupla contagem; se `auditPolicy.sampleRate < 1.0`, sinaliza explicitamente que os números são estimados por amostragem), latência média/`p95`, taxa de `matched = false` / `hasErrors`, distribuição por valor do campo principal de saída (`primaryOutputField`) e tabela de **hit-rate por regra** (`appliedRuleId` no `NATIVE` ou `(decisionName, status)` no `APACHE_KIE_DMN`) com `%` sobre o total.
- `CA-02` **Detecção de regras mortas:** Cruza regras habilitadas da versão publicada ativa com os disparos registrados nos últimos `N` dias (`deadRuleWindowDays`, padrão `30`), destacando regras com `0` matches e informando `lastMatchedAt` (quando houver disparo mais antigo).
- `CA-03` **Alertas de *decision drift*:** Usuário configura política `driftPolicy` por motor (`enabled`, `primaryOutputField`, `baselineWindowHours`, `currentWindowHours`, `maxDeltaPercent` padrão `15%`, `minSamples` padrão `100`). Quando o desvio absoluto entre janela atual e baseline ultrapassa `maxDeltaPercent` (respeitando `minSamples`), o sistema abre alerta `OPEN` visível no Portal e permite reconhecimento (`ACKNOWLEDGED`).
- `CA-04` **Zero impacto nos runtimes:** Toda agregação ocorre em consumer group independente no `control-plane`, sem adicionar carga nem chamadas extras nos runtimes isolados.

### 1.5 Escopo, Fora de Escopo e Dependências
- **Inclui:** consumidor agregador de `decisions.audit.v1`, *rollups* horários no MongoDB, cálculo de regras mortas, motor periódico de detecção de *drift* com política configurável e painéis no Portal.
- **Não inclui (fora de escopo desta fatia):** notificações externas (Slack/Teams/PagerDuty/e-mail — podem ser acopladas via webhook em evolução futura); modelos de detecção de drift multivariado (PSI/KS sobre features brutas).
- **Dependências:** **`US-024`** (tópico `plataforma-decisao.decisions.audit.v1` com retenção e campos mascarados) e `US-004`/`US-012` (lista de regras/decisões da versão publicada).

---

## Camada 2 — Refinamento Técnico / Engenharia de Software (`refinar-historia-tecnica`)

### 2.1 Análise de Impacto Arquitetural
- **Decisão Arquitetural:** coberta por **`ADR-0007-trilha-auditoria-lgpd-e-analytics-assincrono.md`** (definida em `US-024`) — **não requer ADR adicional**.
- **Backend (`control-plane` — novo pacote `com.plataformadecisao.controlplane.analytics`):**
  - Consumidor Kafka em **grupo independente** `plataforma-decisao.control-plane.analytics` lendo `plataforma-decisao.decisions.audit.v1` e **filtrando `variant != "SHADOW"`** antes de incrementar `totalCount`/`ruleHitCounts`/`outputDistributions` (evitando dupla contagem durante experimentos `US-022`; execuções sombra podem ser contabilizadas apenas no contador separado `shadowCount`).
  - Atualização incremental de *rollups* horários (`bucketStart` truncado em hora UTC) via `$inc` atômico em `decision_analytics_rollups` — evitando scans pesados em `decision_audit_logs`!
  - `DriftDetectionScheduler`: executa periodicamente (ex.: a cada `5 min`) usando *lease* distribuído simples (padrão `ADR-0004`) para impedir alertas duplicados em `control-plane` multi-réplica.
  - `DeadRulesAnalyzerService`: lê regras habilitadas do snapshot publicado mais recente e cruza com os *rollups* / `lastMatchedAt`.
- **Frontend Angular (`apps/frontend/src/app/features/analytics/`):**
  - Rotas lazy `/engines/:engineKey/analytics` e `/kie-engines/:engineKey/analytics`, além de card resumo de alertas de *drift* abertos no topo da visão geral.

### 2.2 Contratos REST (OpenAPI)

| Método e Rota | Request DTO / Query | Response (`2xx`) | Erros (`ProblemDetail`) | Idempotência |
| :--- | :--- | :--- | :--- | :--- |
| `GET /api/v1/{base}/{engineKey}/analytics/summary` | Query: `window=1h\|24h\|7d\|30d`, `ruleVersion?` | `200 OK` (`AnalyticsSummaryResponse`) | `400`, `404` | Sim (`GET`) |
| `GET /api/v1/{base}/{engineKey}/analytics/rule-hit-rate` | Query: `window`, `ruleVersion?` | `200 OK` (`RuleHitRateResponse[]`) | `400`, `404` | Sim (`GET`) |
| `GET /api/v1/{base}/{engineKey}/analytics/dead-rules` | Query: `days?` (default `30`) | `200 OK` (`DeadRuleResponse[]`) | `400`, `404` | Sim (`GET`) |
| `GET /api/v1/{base}/{engineKey}/analytics/drift-alerts` | Query: `status=OPEN\|ACKNOWLEDGED\|RESOLVED`, `page`, `size` | `200 OK` (`PagedResponse<DriftAlertResponse>`) | `404` | Sim (`GET`) |
| `POST /api/v1/{base}/{engineKey}/analytics/drift-alerts/{alertId}/acknowledge` | `{ note? }` | `200 OK` | `404`, `409 INVALID_STATE` | Sim |
| `PUT /api/v1/{base}/{engineKey}` | Campo aditivo `driftPolicy` (`enabled`, `primaryOutputField`, `baselineWindowHours`, `currentWindowHours`, `maxDeltaPercent`, `minSamples`, `deadRuleWindowDays`) | `200 OK` | `422 INVALID_DRIFT_POLICY` | Sim (otimista) |

### 2.3 Mensageria Kafka (KRaft)
- **Tópico consumido (reuso de `US-024`):** `plataforma-decisao.decisions.audit.v1`
- **Consumer Group próprio:** `plataforma-decisao.control-plane.analytics`
- **DLT / Retry:** reutiliza `DefaultErrorHandler` + `plataforma-decisao.decisions.audit.v1-dlt`.
- **Idempotência:** coleção auxiliar `analytics_processed_events` (`_id = decisionId`, TTL `24h`) ou *dedup* antes do `$inc` garantindo contagem exata mesmo após rebalanceamento Kafka.

### 2.4 Modelagem MongoDB (`plataforma_decisao_db`)
- **Coleção `decision_analytics_rollups`:**
  - Campos: `_id` (`engineType:engineKey:ruleVersion:bucketHourIso`), `engineType`, `engineKey`, `ruleVersion`, `bucketStart` (`Instant`), `totalCount`, `shadowCount`, `matchedCount`, `unmatchedCount`, `errorCount`, `latencySumMs`, `latencyBuckets` (`Map`), `ruleHitCounts` (`Map<String, Long>`), `outputDistributions` (`Map<String, Map<String, Long>>`), `expiresAt`.
  - Índices: `{ engineType: 1, engineKey: 1, bucketStart: -1 }`, `{ expiresAt: 1 }` (**TTL `180` dias**).
- **Coleção `analytics_processed_events`:** `{ _id (decisionId), expiresAt }` (**TTL `24h`**, usada para idempotência do `$inc` em rebalanceamento Kafka).
- **Coleção `drift_alerts`:**
  - Campos: `_id`, `engineType`, `engineKey`, `metricName`, `fieldValue`, `baselinePercent`, `currentPercent`, `deltaPercent`, `sampleCount`, `status` (`OPEN`|`ACKNOWLEDGED`|`RESOLVED`), `detectedAt`, `acknowledgedBy`, `acknowledgedAt`, `note`.
  - Índices: `{ engineType: 1, engineKey: 1, status: 1, detectedAt: -1 }`.
- **Coleção `engines` / `kie_engines`:** subdocumento opcional `driftPolicy`.

### 2.5 Impacto Frontend Angular 22+
- **Rotas lazy:** `/engines/:engineKey/analytics` e `/kie-engines/:engineKey/analytics`.
- **Componentes (`OnPush`, `Signals`):** `AnalyticsKpiCardsComponent`, `OutputDistributionChartComponent` (barras SVG nativas leves, sem biblioteca pesada para preservar orçamento do bundle), `RuleHitRateTableComponent` (barra visual de `%` + badge `Morta`), `DriftAlertsBannerComponent` e modal de configuração de `driftPolicy`.
- **Estados de UX:** `loading`, `empty` (*"Sem volume suficiente nesta janela"*), `error` (`ProblemDetail`).

### 2.6 Requisitos Não Funcionais (Segurança, Performance, Observabilidade)
- **Segurança & LGPD:** armazena apenas contagens agregadas de valores categóricos (nunca indexa campos marcados com `pii = true` da `US-024`, bloqueando validação em `driftPolicy.primaryOutputField`).
- **Performance:** queries sobre *rollups* horários (`<= 720` documentos para `30d`) respondem `< 100 ms` p95; teto de cardinalidade (`MAX_DISTINCT_VALUES = 50` por campo, agrupando excedentes em `"__OTHER__"`).
- **Observabilidade:** gauges `plataforma_decisao_drift_alerts_open` (`engineType`, `engineKey`) e `plataforma_decisao_dead_rules_count`.

### 2.7 Decomposição em Tarefas Técnicas
- [ ] **Backend Domain/Application:** Criar pacote `analytics` com agregador de rollups, `DeadRulesAnalyzerService` e `DriftDetectionService` (validação `minSamples`, teto de cardinalidade e bloqueio de campo PII).
- [ ] **Backend Adapters (Kafka/Mongo/Web):** Consumidor em grupo `control-plane.analytics` com dedup, coleções `decision_analytics_rollups` (TTL `180d`) e `drift_alerts`, scheduler com *lease* e rotas `/analytics/*`.
- [ ] **Frontend Angular:** Criar feature `features/analytics/` com gráficos SVG leves, tabela *hit-rate*, aba regras mortas e gestão de alertas de *drift*.
- [ ] **Testes Unitários / Mutação / Integração / E2E:** Unitários de cálculo de delta, `minSamples` e truncamento de cardinalidade; Testcontainers (`mongo:8` + `apache/kafka:4.2.2`) validando consistência de *rollups* e disparo de alerta; PITest `>= 80%`; Vitest/StrykerJS `>= 75%`; Playwright E2E.
- [ ] **Documentação / Sync:** Atualizar `contratos-rest-control-plane.md`, promover `RN-027` e atualizar `CHANGELOG.md`.

---

## Camada 3 — Qualidade e Casos de Teste BDD (`garantir-qualidade`)

```gherkin
# language: pt
Funcionalidade: Decision Analytics (hit-rate por regra, regras mortas e alertas de drift)

  Cenário: CT-01 Agregação idempotente de eventos de auditoria em rollups horários
    Dado eventos produtivos e eventos "SHADOW" recebidos em "plataforma-decisao.decisions.audit.v1"
    Quando o consumidor "plataforma-decisao.control-plane.analytics" processa os eventos, incluindo um decisionId duplicado
    Então os rollups horários incrementam totalCount, ruleHitCounts e outputDistributions apenas uma vez por decisionId produtivo
    E eventos "SHADOW" são contabilizados separadamente em shadowCount sem inflar totalCount

  Cenário: CT-02 Cálculo de summary e hit-rate por regra na janela solicitada
    Dado rollups horários persistidos para o motor "motor-credito" nos últimos 7 dias
    Quando o usuário consulta GET "/api/v1/engines/motor-credito/analytics/summary?window=7d" e "/rule-hit-rate?window=7d"
    Então o sistema devolve total de avaliações, taxa de matched, latência média, distribuição de saídas e hit-rate percentual consistente por regra

  Cenário: CT-03 Teto de cardinalidade na distribuição de valores de saída
    Dado um campo de saída com mais de 50 valores distintos
    Quando os rollups e sumários são consolidados
    Então apenas os 50 valores permitidos são mantidos individualmente e os excedentes são agrupados em "__OTHER__"

  Cenário: CT-04 Detecção de regras mortas na janela configurável
    Dado regras habilitadas na versão publicada ativa de um motor
    Quando o usuário consulta "/analytics/dead-rules?days=30"
    Então regras sem nenhum disparo nos últimos 30 dias são listadas como mortas com lastMatchedAt quando existir disparo anterior

  Cenário: CT-05 Geração e reconhecimento de alerta de decision drift respeitando minSamples
    Dado uma política driftPolicy habilitada com minSamples 100 e maxDeltaPercent 15
    Quando a distribuição atual desvia acima de 15% em relação ao baseline com ao menos 100 amostras
    Então um alerta de drift com status "OPEN" é criado
    E o usuário consegue reconhecê-lo alterando o status para "ACKNOWLEDGED"

  Cenário: CT-06 Bloqueio de campo PII em driftPolicy.primaryOutputField
    Dado um motor cujo campo "cpf" está marcado como PII em auditPolicy
    Quando o usuário tenta atualizar driftPolicy com primaryOutputField igual a "cpf"
    Então o sistema rejeita a atualização com HTTP 422 "INVALID_DRIFT_POLICY"
```

### Matriz de Rastreabilidade (BDD -> Testes)

| Caso | Critério / RN | Camada Principal | Arquivo / Classe de Teste |
| :--- | :--- | :--- | :--- |
| `CT-01` | `CA-01`, `CA-04`, `RN-025`, `RN-027` | Unitário + Integração | `AnalyticsServicesTest`, `Onda3ScaleAnalyticsConnectorsIT` |
| `CT-02` | `CA-01`, `RN-013`, `RN-017`, `RN-027` | Unitário + Integração + Frontend + E2E | `AnalyticsServicesTest`, `Onda3ScaleAnalyticsConnectorsIT`, `analytics.store.spec.ts`, `onda3-scale-analytics-connectors.spec.ts` |
| `CT-03` | `CA-01`, `RN-027` | Unitário | `AnalyticsCoreTest`, `AnalyticsServicesTest` |
| `CT-04` | `CA-02`, `RN-027` | Unitário + Integração + E2E | `AnalyticsServicesTest`, `Onda3ScaleAnalyticsConnectorsIT`, `onda3-scale-analytics-connectors.spec.ts` |
| `CT-05` | `CA-03`, `RN-027` | Unitário + Integração + Frontend + E2E | `AnalyticsCoreTest`, `AnalyticsServicesTest`, `Onda3ScaleAnalyticsConnectorsIT`, `analytics.store.spec.ts` |
| `CT-06` | `CA-01`, `RN-025`, `RN-027` | Unitário + Integração | `AnalyticsServicesTest`, `Onda3ScaleAnalyticsConnectorsIT` |

---

## Camada 4 — Registro de Entrega e Sincronização (`escrever-documentacao`)

- **Status:** `concluida` (`2026-12-25`, Onda 3 — `EP-008`).
- **Principais entregas:**
  - `DriftPolicy`, `DriftViolation`, `DriftDeltaCalculator` e `CardinalityCap` (`MAX_DISTINCT_VALUES = 50`, `"__OTHER__"`) em `decision-core`.
  - Pacote hexagonal `analytics` no `control-plane` (`AnalyticsIngestionService` dedup `decisionId` e exclusão de `SHADOW` do total, `AnalyticsQueryService` com bloqueio PII `422 INVALID_DRIFT_POLICY`, `DriftDetectionService` + scheduler, `DecisionAnalyticsKafkaListener` grupo `plataforma-decisao.control-plane.analytics`, coleções TTL `180d`/`24h` e `drift_alerts`, `AnalyticsController`).
  - Feature Angular lazy `features/analytics/` (`/engines/:engineKey/analytics` e `/kie-engines/:engineKey/analytics`) com gráfico SVG nativo leve, KPIs, tabela *hit-rate*, aba de regras mortas e banner/acknowledge de drift.
- **Verificação:** `decision-core` PITest **`80%`**, `control-plane` PITest **`80%`** (`1259/1566`, linha `97%`), `Onda3ScaleAnalyticsConnectorsIT` green, StrykerJS `analytics` **`90.16%`** (`analytics-api.service.ts` `100%`, `analytics.store.ts` `81.82%`), Playwright E2E **`18/18`**.
- **Sincronização:** `docs/contratos-rest-control-plane.md`, `RN-027` (`ativa`), `README.md` e `CHANGELOG.md`.
