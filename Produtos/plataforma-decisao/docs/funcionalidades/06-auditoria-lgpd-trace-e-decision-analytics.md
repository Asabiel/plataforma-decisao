---
tipo: documentacao-capacidade
camada: docs-produto
projeto: plataforma-decisao
status: ativo
atualizado_em: 2026-12-30
epicos: [EP-007, EP-008]
historias: [US-024, US-026]
regras_negocio: [RN-008, RN-013, RN-015, RN-023, RN-025, RN-027]
adrs: [ADR-0007]
tags: [funcionalidades, auditoria, lgpd, pii, decision-trace, analytics, drift, regras-mortas]
---

# 6. Auditoria LGPD, Explicabilidade Individual e Decision Analytics

---

## 1. Visão Geral e Escopo da Capacidade

Responde com rigor regulatório e privacidade desde a origem às perguntas ***"Por que o pedido X recebeu essa decisão?"*** (*Decision Trace* LGPD) e ***"Como minhas regras estão performando em produção e há sinais de desvio?"*** (*Decision Analytics*, regras mortas e alertas de *drift*).

- **Personas atendidas:** Analista de Regras de Negócio (`PER-01`), Auditoria / Compliance / LGPD (`PER-03`) e SRE / Operações (`PER-02`).
- **Princípio arquitetural (`ADR-0007`):** um único tópico canônico (`plataforma-decisao.decisions.audit.v1`) recebe eventos **já mascarados na origem** e é consumido por ***consumer groups* independentes** (Auditoria e Analytics), sem competir entre si nem impactar a latência síncrona dos runtimes (`RN-008`).

---

## 2. Fluxo Arquitetural

```mermaid
flowchart LR
    RT["Runtimes Isolados<br/>(NATIVE & APACHE_KIE_DMN)"] -->|"PiiMasker pré-emissão<br/>+ ArrayBlockingQueue(4096)"| K["Apache Kafka 4.2.2<br/>(decisions.audit.v1)"]
    K -->|"Group: control-plane.audit"| Aud["Control Plane: audit<br/>(idempotente por decisionId)"]
    K -->|"Group: control-plane.analytics"| Ana["Control Plane: analytics<br/>(dedup TTL 24h · sem SHADOW)"]
    Aud --> DBA[("decision_audit_logs<br/>(TTL dinâmico / motor)")]
    Ana --> DBN[("decision_analytics_rollups (TTL 180d)<br/>drift_alerts")]
    DBA --> UI["Portal Angular<br/>(/audit · /audit/:decisionId)"]
    DBN --> UIA["Painel Analytics & Drift<br/>(e Backtesting AUDIT_SAMPLE)"]
```

---

## 3. Detalhamento das Funcionalidades

### 3.1 Privacidade por Design e Mascaramento LGPD na Origem (`US-024`, `ADR-0007`, `RN-025`)

Dados pessoais sensíveis **jamais** trafegam na rede Kafka nem são persistidos em texto puro no MongoDB.

- **Configuração por motor (`auditPolicy`):**
  - `enabled` (`true`/`false`), `sampleRate` (`0.0..1.0`), `retentionDays` (TTL dinâmico em `expiresAt`), `maskingMode` (**`REDACT`** → `"***"` ou **`SHA256_HASH`** com `APP_AUDIT_MASKING_SALT` via env var/Secret) e `maskedFields[]`.
  - Em motores nativos, qualquer campo de entrada/saída marcado com **`pii = true`** no contrato também é mascarado automaticamente.
  - A política viaja dentro de cada snapshot publicado (`rules.published.v1` / `kie.rules.published.v1`), preservando autonomia *offline* nos runtimes.
- **Engine `PiiMasker` (`decision-core`):** suporta caminhos aninhados, listas e proteção de profundidade máxima (**`MAX_DEPTH = 16`**), executado **antes** da serialização para o Kafka.
- **Fila limitada não-bloqueante:** `KafkaAuditEventDispatcherAdapter` / `KafkaKieAuditEventDispatcherAdapter` utilizam `ArrayBlockingQueue(4096)` (`APP_AUDIT_QUEUE_CAPACITY`). Lentidão ou indisponibilidade do broker nunca degrada `POST /api/v1/evaluate` (`RN-008`).

### 3.2 Trilha Persistida TTL e Decision Trace Visual (`/audit`) (`US-024`, `RN-025`)

Reconstrói individualmente o caminho lógico percorrido por cada avaliação produtiva para atendimento ao cliente, auditoria regulatória e investigação técnica.

- **Persistência idempotente:** `DecisionAuditKafkaListener` (`group.id = plataforma-decisao.control-plane.audit`) insere em `decision_audit_logs` com `_id = decisionId`. Reentregas do Kafka são seguras.
- **Expiração automática por motor:** índice TTL `expireAfterSeconds: 0` sobre `expiresAt` (`evaluatedAt + retentionDays`).
- **Envelope `DecisionAuditRecord`:** `decisionId`, `correlationId`, `engineType`, `engineKey`, `ruleVersion`, `variant` (`CHAMPION`/`CHALLENGER`/`SHADOW`), `instanceId`, `matched`, `appliedRuleId`, `hasErrors`, `evaluationTimeMs`, `inputMasked`, `outputMasked`, `trace[]` e `evaluatedAt`.
- **Consulta no Portal (`/audit` e `/audit/:decisionId`):**
  - Filtros combináveis por `engineType`, `engineKey`, `ruleVersion`, `variant`, `correlationId`, `matched`, `hasErrors` e intervalo de datas (**janela máxima de `31` dias**, `400 INVALID_AUDIT_QUERY` acima disso).
  - Visualização passo a passo do `trace[]`: em `NATIVE`, exibe `ruleId`, `order`, `priority`, `status` e `conditionResults`; em `APACHE_KIE_DMN`, exibe os nós DRD avaliados (`decisionId`, `decisionName`, `status`, `messages`).
- **Integração com Backtesting:** `AuditQueryService.findRecentSamples` fornece amostras já mascaradas para jobs `AUDIT_SAMPLE` em [Simulação e Backtesting](./03-simulacao-qualidade-preventiva-e-ia.md).

### 3.3 Decision Analytics, Regras Mortas e Alertas de Drift (`US-026`, `ADR-0007`, `RN-027`)

Monitora o comportamento estatístico das decisões ao longo do tempo sem onerar o banco de auditoria nem misturar avaliações de sombra.

- **Consumidor desacoplado:** `group.id = plataforma-decisao.control-plane.analytics` lendo `plataforma-decisao.decisions.audit.v1` com deduplicação em `analytics_processed_events` (TTL `24h`) e agregações em `decision_analytics_rollups` (TTL **`180` dias**).
- **Exclusão de `SHADOW` e proteção de cardinalidade:** avaliações de variante `SHADOW` não inflam os totais produtivos; distribuições categóricas aplicam teto **`CardinalityCap = 50`** agrupando excedentes em **`__OTHER__`**.
- **Visões analíticas (`window = 1h | 24h | 7d | 30d`):**
  - **Resumo (`/analytics/summary`):** volume total, indicador `sampled`, latência média e distribuição do campo de saída.
  - ***Hit-rate* (`/analytics/rule-hit-rate`):** percentual de disparo por regra/decisão (`dead = true` quando `0` disparos).
  - **Regras mortas (`/analytics/dead-rules?days=`):** lista todas as regras habilitadas da versão publicada sem disparo na janela (padrão `30` dias), exibindo `lastMatchedAt` quando disponível.
- **Detecção automática de *Decision Drift* (`driftPolicy`):**
  - Configurável por motor (`enabled`, `primaryOutputField`, `baselineWindowHours`, `currentWindowHours`, `maxDeltaPercent`, `minSamples`, `deadRuleWindowDays`).
  - **Proteção LGPD:** rejeita com `422 INVALID_DRIFT_POLICY` se `primaryOutputField` apontar para campo com `pii=true` ou incluído em `auditPolicy.maskedFields`.
  - Scheduler periódico (`APP_ANALYTICS_DRIFT_FIXED_DELAY_MS=300000`, `5 min`) compara janela atual vs baseline e só dispara alerta quando o volume atinge `minSamples` (evitando falsos positivos em baixo tráfego).
  - Ciclo de vida dos alertas (`/analytics/drift-alerts`): `OPEN` → `acknowledge` → `ACKNOWLEDGED` (e `RESOLVED`; `409 INVALID_STATE` em transição inválida).

---

## 4. Referência Técnica Consolidada

### 4.1 Endpoints REST (`control-plane :8080`, `base = engines | kie-engines`)

| Método | Rota | Descrição |
| :--- | :--- | :--- |
| `GET` | `/api/v1/audit/decisions` | Busca paginada na trilha de auditoria (janela máx. `31` dias) |
| `GET` | `/api/v1/audit/decisions/{decisionId}` | Detalhe mascarado LGPD + `trace[]` passo a passo |
| `GET` | `/api/v1/{base}/{engineKey}/analytics/summary` | Resumo produtivo, latência média e distribuição (`__OTHER__`) |
| `GET` | `/api/v1/{base}/{engineKey}/analytics/rule-hit-rate` | Hit-rate percentual por regra/decisão |
| `GET` | `/api/v1/{base}/{engineKey}/analytics/dead-rules?days=` | Regras habilitadas sem disparo na janela |
| `GET` | `/api/v1/{base}/{engineKey}/analytics/drift-alerts?status=` | Listagem paginada de alertas de *drift* |
| `POST` | `/api/v1/{base}/{engineKey}/analytics/drift-alerts/{alertId}/acknowledge` | Reconhece alerta `OPEN` → `ACKNOWLEDGED` |

### 4.2 Coleções MongoDB, Tópicos Kafka e Configuração

- **Coleções:** `decision_audit_logs` (TTL dinâmico em `expiresAt`), `analytics_processed_events` (TTL `24h`), `decision_analytics_rollups` (TTL `180d`) e `drift_alerts`.
- **Tópico Kafka:** `plataforma-decisao.decisions.audit.v1` (+ `-dlt`), consumido pelos grupos `plataforma-decisao.control-plane.audit` e `plataforma-decisao.control-plane.analytics`.
- **Variáveis-chave:** `APP_AUDIT_ENABLED`, `APP_AUDIT_MASKING_SALT`, `APP_AUDIT_INCLUDE_TRACE`, `APP_AUDIT_QUEUE_CAPACITY` (`4096`), `APP_AUDIT_CONSUMER_GROUP_ID`, `APP_ANALYTICS_CONSUMER_GROUP_ID`, `APP_ANALYTICS_DRIFT_SCHEDULER_ENABLED`, `APP_ANALYTICS_DRIFT_FIXED_DELAY_MS` (`300000`).

### 4.3 Principais Erros (`ProblemDetail` — RFC 9457)

| Status | `code` | Gatilho |
| :--- | :--- | :--- |
| `400` | `INVALID_AUDIT_QUERY` / `INVALID_ANALYTICS_QUERY` | Janela `> 31` dias na auditoria ou `days` fora de `1..365` |
| `404` | `AUDIT_RECORD_NOT_FOUND` / `DRIFT_ALERT_NOT_FOUND` | Registro ou alerta inexistente |
| `409` | `INVALID_STATE` | `acknowledge` em alerta que não está `OPEN` |
| `422` | `INVALID_AUDIT_POLICY` / `INVALID_DRIFT_POLICY` | Política inválida ou `primaryOutputField` sensível (PII) |

---

## 5. Rastreabilidade e Navegação

- **ADR:** [ADR-0007](../../contexto/adrs/ADR-0007-trilha-auditoria-lgpd-e-analytics-assincrono.md)
- **Histórias:** [US-024](../../historias/concluidas/US-024-trilha-auditoria-persistida-decision-trace-visual.md), [US-026](../../historias/concluidas/US-026-decision-analytics-hit-rate-e-deteccao-drift.md)
- **Contratos:** [contratos-rest-control-plane.md](../contratos-rest-control-plane.md)
- **Navegação:** [← 5. Decision Intelligence Híbrida & Experimentação](./05-decision-intelligence-hibrida-e-experimentacao.md) · [README principal](../../README.md) · [Próxima: 7. Governança, Multi-Tenancy, Promoção & GitOps →](./07-governanca-multitenancy-promocao-e-gitops.md)
