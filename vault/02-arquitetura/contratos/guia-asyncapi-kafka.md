---
tipo: contrato
camada: 02-arquitetura
status: ativo
atualizado_em: 2026-11-20
tags: [kafka, asyncapi, eventos, dlt, idempotencia, kraft]
---

# Guia de Contratos Assíncronos e Apache Kafka 4.x (KRaft)

Diretrizes obrigatórias para design de tópicos, contratos de eventos, entrega confiável, idempotência e tratamento de falhas no Apache Kafka 4.x.

---

## 1. Convenção de Tópicos

- **Tópico principal de domínio:** `<contexto>.<entidade>.<evento>.v1`
  - Exemplo: `orders.order.created.v1`, `payments.payment.approved.v1`
- **Tópicos de retry / Dead Letter Topic (DLT):**
  - Padrão Spring Kafka `@RetryableTopic`: `<tópico-original>-retry-<n>` e `<tópico-original>-dlt` (ou `<tópico-original>.dlt` quando configurado explicitamente; documente na história técnica o padrão escolhido e mantenha uniforme no projeto).
- **Partition Key:** use sempre o identificador do agregado (ex.: `orderId`) para preservar a ordenação por entidade sem criar gargalo em partição única.

---

## 2. Envelope Padrão de Eventos (Inspirado em CloudEvents)

Todos os eventos publicados devem usar formato JSON UTF-8 com envelope padronizado:

```json
{
  "eventId": "01934a8b-7f21-7000-8a11-3c9f01a2b3c4",
  "eventType": "orders.order.created",
  "eventVersion": "1.0",
  "occurredAt": "2026-11-20T14:15:30Z",
  "source": "orders-service",
  "correlationId": "8f2c1a90-4a12-4c11-9d21-10f03e220001",
  "aggregateId": "ord-12345",
  "payload": {
    "orderId": "ord-12345",
    "customerId": "cust-998",
    "totalAmount": 199.90,
    "currency": "BRL"
  }
}
```

### Headers Kafka Recomendados
- `eventId`: UUID único do evento
- `eventType`: tipo do evento
- `correlationId`: rastreamento ponta a ponta
- `contentType`: `application/json`

---

## 3. Semântica de Entrega, Retry, DLT e Idempotência

1. **Entrega At-Least-Once:** assuma que mensagens podem chegar duplicadas ou fora de ordem entre agregados diferentes.
2. **Consumidor Idempotente (Obrigatório):** registre o `eventId` processado (ex.: coleção `processed_events` no MongoDB com índice único em `eventId` + TTL configurável ou chave composta `(consumerGroup, eventId)`). Antes de processar, verifique se o evento já foi consumido com sucesso.
3. **Estratégia de Retry + DLT:**
   - Erros transientes (timeout de banco, indisponibilidade temporária): retry não-bloqueante com backoff exponencial via `@RetryableTopic`.
   - Erros permanentes (payload inválido, violação irreversível de contrato): encaminhar imediatamente para DLT (excluir exceções de validação da lista de retry) e logar com `correlationId` e motivo da falha.
4. **Atomicidade Banco + Mensageria:** para fluxos onde perder um evento após gravar no MongoDB é inaceitável, adote **Outbox Pattern** (gravar documento + evento `outbox_events` na mesma operação/transação e publicar via relay/scheduler).

---

## 4. Evolução de Schema (Compatibilidade)

- Adicione novos campos sempre como opcionais/nullable (`BACKWARD` compatibility).
- Nunca altere tipo ou remova campo obrigatório em tópico `v1`; crie versão `v2` (`<contexto>.<entidade>.<evento>.v2`) se houver quebra de contrato.
- **Kafka 4.x (KRaft):** não utilize classes, propriedades ou annotations legadas de ZooKeeper (`EmbeddedKafkaZKBroker`, etc.).
