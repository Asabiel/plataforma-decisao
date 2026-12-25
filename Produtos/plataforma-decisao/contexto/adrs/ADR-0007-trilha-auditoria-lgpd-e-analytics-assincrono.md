---
id: ADR-0007
tipo: adr
camada: 02-arquitetura
status: aceita
data: 2026-12-25
atualizado_em: 2026-12-25
decisores: [Equipe / IA]
tags: [adr, arquitetura, auditoria, lgpd, decision-trace, kafka, ttl, backtesting]
---

# ADR-0007 — Trilha de Auditoria LGPD Pré-Emissão e Analytics Assíncrono

## Contexto e Declaração do Problema
Mercados regulados exigem explicabilidade individual por decisão (*"por que o pedido X foi negado?"*), rastreabilidade por `decisionId` e `correlationId`, e proteção estrita de dados pessoais (LGPD). Ao mesmo tempo, persistir logs de avaliação diretamente no caminho síncrono violaria a autonomia dos runtimes (`RN-008`) e comprometeria a latência. Além disso, capacidades futuras de *Decision Analytics* e detecção de *drift* (`EP-008`, `US-026`) e amostras para *Backtesting* (`US-023`) precisam consumir os mesmos eventos sem competir com a trilha de auditoria.

---

## Fatores de Decisão
- **Privacidade por design (LGPD / `RN-025`):** dados sensíveis (`pii=true` no contrato nativo ou `auditPolicy.maskedFields` no motor) jamais devem trafegar na rede ou ser persistidos em texto puro.
- **Não-bloqueio do caminho crítico (`RN-008`):** indisponibilidade ou lentidão do Kafka não pode degradar `POST /api/v1/evaluate`.
- **Idempotência e retenção controlada:** reentregas do Kafka devem ser seguras e o armazenamento em MongoDB precisa expirar automaticamente por motor (`retentionDays`).
- **Extensibilidade para Analytics (`EP-008`):** um único tópico canônico deve permitir múltiplos *consumer groups* independentes (Auditoria, Analytics, Data Lake/SIEM).

---

## Opções Consideradas
1. **Opção A — Gravação síncrona em banco relacional/MongoDB a partir dos runtimes:** acoplaria os runtimes ao banco de dados, violando `RN-008` e aumentando latência p99.
2. **Opção B — Mascaramento pré-emissão nos runtimes + fila limitada em memória + tópico Kafka `decisions.audit.v1` + persistência TTL no `control-plane`:** mantém runtimes sem banco, garante zero vazamento de PII e habilita *consumer groups* independentes.
3. **Opção C — Mascarar PII apenas no consumidor do `control-plane`:** exporia dados sensíveis em texto puro dentro do tópico Kafka e em logs/DLTs intermediários.

---

## Decisão Tomada
**Opção escolhida:** **Opção B — Mascaramento pré-emissão + fila assíncrona limitada + Kafka `decisions.audit.v1`**, porque atende LGPD desde a origem, protege o caminho síncrono e viabiliza reuso direto por `US-023` (`AUDIT_SAMPLE`) e `US-026` (*Decision Analytics*).

Principais decisões de implementação:
- **`decision-core` (`com.plataformadecisao.core.audit`):**
  - `InputFieldDefinition` e `OutputFieldDefinition` estendidos com flag `boolean pii` (construtores legados preservados).
  - `AuditPolicy` (`enabled`, `sampleRate`, `retentionDays`, `maskingMode`, `maskedFields`) propagada no topo de `PUT/GET /api/v1/{engines|kie-engines}/{key}` e dentro de cada snapshot publicado (`rules.published.v1` / `kie.rules.published.v1`), preservando autonomia offline.
  - `PiiMasker` aplica `REDACT` (`"***"`) ou `SHA256_HASH` (com `APP_AUDIT_MASKING_SALT` via env var/Secret) suportando caminhos aninhados, listas e teto de profundidade `MAX_DEPTH=16`.
  - `DecisionAuditRecord` define o envelope canônico com `decisionId`, `correlationId`, `engineType`, `engineKey`, `ruleVersion`, `variant`, `instanceId`, `matched`, `appliedRuleId`, `hasErrors`, `evaluationTimeMs`, `inputMasked`, `outputMasked`, `trace` e `evaluatedAt`.
- **`engine-runtime` & `kie-engine-runtime`:**
  - `POST /api/v1/evaluate` gera e retorna `decisionId` (UUID) e `variant`.
  - `KafkaAuditEventDispatcherAdapter` / `KafkaKieAuditEventDispatcherAdapter` usam `ArrayBlockingQueue(4096)` não-bloqueante (`APP_AUDIT_QUEUE_CAPACITY`), publicando em `plataforma-decisao.decisions.audit.v1`.
  - No nativo, `trace` captura `ruleId`, `order`, `priority`, `status` e `conditionResults`; no KIE DMN, captura os nós DRD avaliados (`decisionId`, `decisionName`, `status`, `messages`).
- **`control-plane` (`com.plataformadecisao.controlplane.audit`):**
  - `DecisionAuditKafkaListener` (`group.id = plataforma-decisao.control-plane.audit`) e `AuditIngestionService` realizam inserção idempotente por `_id = decisionId` em `decision_audit_logs`.
  - Índice TTL `expireAfterSeconds: 0` sobre `expiresAt` (`evaluatedAt + retentionDays`), permitindo retenção granular por motor.
  - `AuditController` (`/api/v1/audit/decisions` e `/api/v1/audit/decisions/{decisionId}`) impõe janela máxima de consulta de `31` dias (`400`).
  - `AuditQueryService.findRecentSamples` fornece amostras já mascaradas para jobs `AUDIT_SAMPLE` do backtesting (`US-023`).
- **Consumer groups futuros (`EP-008`):** `US-026` (*Decision Analytics*) consumirá `plataforma-decisao.decisions.audit.v1` em consumer group próprio (`plataforma-decisao.control-plane.analytics`) sem interferir em `decision_audit_logs`.

---

## Consequências

### Positivas
- Conformidade LGPD garantida antes da serialização para a rede.
- Zero degradação em `POST /api/v1/evaluate` mesmo com Kafka lento ou indisponível.
- Rastreabilidade ponta a ponta (`decisionId`, `correlationId`, `variant`, trace passo a passo) no Portal (`/audit` e `/audit/:decisionId`).
- Desacoplamento limpo para *Backtesting* (`AUDIT_SAMPLE`) e futuro *Decision Analytics* / SIEM.

### Negativas / Trade-offs e Mitigações
- Em saturação extrema da fila (`4096` eventos), registros de auditoria podem ser descartados — *Mitigação:* `APP_AUDIT_QUEUE_CAPACITY` configurável e isolamento estrito para nunca bloquear a decisão de negócio (`RN-008`).
- Retenção longa em MongoDB aumenta uso de disco — *Mitigação:* TTL obrigatório via `expiresAt` por motor; arquivamento cold/WORM pode consumir o tópico Kafka via Kafka Connect externo.

---

## Links e Referências
- Histórias relacionadas: `US-023`, `US-024`, `US-026`
- Regras relacionadas: `RN-008`, `RN-013`, `RN-015`, `RN-023`, `RN-025`
- ADRs relacionadas: [ADR-0001](./ADR-0001-arquitetura-multimodulo-control-execution-plane.md), [ADR-0002](./ADR-0002-modelo-regras-outbox-fanout-runtime.md), [ADR-0003](./ADR-0003-motor-apache-kie-dmn.md), [ADR-0006](./ADR-0006-experimentos-shadow-champion-challenger.md)
