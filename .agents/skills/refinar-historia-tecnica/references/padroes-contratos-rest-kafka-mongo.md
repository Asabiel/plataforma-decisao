# Padrões de Contratos Técnicos (REST, Kafka e MongoDB)

Use estes exemplos como referência ao preencher a Camada 2 das histórias.

---

## 1. Exemplo de Especificação REST na História

- **Endpoint:** `POST /api/v1/orders`
- **Headers:** `Content-Type: application/json`, `X-Correlation-Id` (opcional na entrada, gerado se ausente), `Idempotency-Key` (UUID)
- **Request (`CreateOrderRequest`):**
  ```json
  {
    "customerId": "cust-123",
    "items": [
      { "sku": "SKU-001", "quantity": 2, "unitPrice": 49.90 }
    ]
  }
  ```
- **Response `201 Created` (`OrderResponse`):**
  - Header: `Location: /api/v1/orders/ord-987`
  ```json
  {
    "id": "ord-987",
    "customerId": "cust-123",
    "status": "CREATED",
    "totalAmount": 99.80,
    "createdAt": "2026-11-20T14:30:00Z"
  }
  ```
- **Erros (`ProblemDetail`):**
  - `400 Bad Request`: campos obrigatórios ausentes ou formato inválido.
  - `409 Conflict`: `Idempotency-Key` já utilizada com payload divergente.
  - `422 Unprocessable Entity`: violação de `RN-XXX` (ex.: `RN-001` pedido sem itens).

---

## 2. Exemplo de Especificação Kafka (KRaft) na História

- **Tópico:** `orders.order.created.v1`
- **Partition Key:** `orderId`
- **DLT:** `orders.order.created.v1-dlt` (após 3 tentativas com backoff exponencial para erros transientes; imediato para erros de contrato).
- **Payload dentro do Envelope Padrão:**
  ```json
  {
    "eventId": "01934a8b-7f21-7000-8a11-3c9f01a2b3c4",
    "eventType": "orders.order.created",
    "eventVersion": "1.0",
    "occurredAt": "2026-11-20T14:30:00Z",
    "source": "orders-service",
    "correlationId": "...",
    "aggregateId": "ord-987",
    "payload": {
      "orderId": "ord-987",
      "customerId": "cust-123",
      "totalAmount": 99.80
    }
  }
  ```

---

## 3. Exemplo de Modelagem e Índices MongoDB na História

- **Coleção:** `orders`
- **Documento (`OrderDocument`):**
  - `_id`: `String` (UUID/ULID gerado pelo domínio ou ObjectId mapeado explicitamente)
  - `customerId`: `String` (indexado)
  - `status`: `String` (`CREATED`, `CONFIRMED`, `CANCELLED`)
  - `items`: array embutido `[{ sku, quantity, unitPrice: Decimal128 }]`
  - `totalAmount`: `Decimal128`
  - `version`: `Long` (`@Version` para controle otimista)
  - `createdAt`, `updatedAt`: `Instant` (UTC)
- **Índices obrigatórios:**
  - `{ customerId: 1, createdAt: -1 }` — listagem paginada por cliente ordenada por data.
  - `{ status: 1 }` — consultas operacionais por status.
- **Coleção auxiliar de idempotência (se houver consumidor Kafka):** `processed_events` com índice único `{ consumerGroup: 1, eventId: 1 }` e índice TTL em `{ processedAt: 1 }` (`expireAfterSeconds`).
