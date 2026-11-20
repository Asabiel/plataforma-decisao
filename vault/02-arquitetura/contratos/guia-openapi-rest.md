---
tipo: contrato
camada: 02-arquitetura
status: ativo
atualizado_em: 2026-11-20
tags: [rest, openapi, contratos, api, rfc9457]
---

# Guia de Contratos REST e OpenAPI 3.1

Diretrizes obrigatórias para desenho e evolução de APIs HTTP/REST no backend Spring Boot 4 e consumo tipado no frontend Angular 22+.

---

## 1. Design de Endpoints e Versionamento

- **Prefixo base versionado:** `/api/v1/<recurso-no-plural>` (ex.: `/api/v1/orders`, `/api/v1/orders/{orderId}/items`).
- **Substantivos no plural**, nunca verbos na URI; ações de transição de estado que não cabem em CRUD simples podem usar sub-recursos de comando (ex.: `POST /api/v1/orders/{orderId}/cancellations` ou `/cancel`).
- **Header de rastreamento:** propagar `X-Correlation-Id` em requisições e respostas.
- **Idempotência em mutações críticas:** suportar `Idempotency-Key` quando especificado na história técnica.

---

## 2. Semântica HTTP e Status Codes

| Operação | Verbo | Sucesso Esperado | Erros Comuns |
| :--- | :--- | :--- | :--- |
| Criar recurso | `POST` | `201 Created` (+ header `Location` e corpo criado) | `400`, `409`, `422` |
| Consultar coleção | `GET` | `200 OK` (envelope paginado) | `400` |
| Consultar item | `GET` | `200 OK` | `404` |
| Atualização completa / idempotente | `PUT` | `200 OK` ou `204 No Content` | `400`, `404`, `409`, `422` |
| Atualização parcial | `PATCH` | `200 OK` | `400`, `404`, `409`, `422` |
| Remover / cancelar | `DELETE` | `204 No Content` | `404`, `409` |

---

## 3. Paginação e Ordenação Padrão

Resposta recomendada para listagens paginadas:

```json
{
  "items": [],
  "page": 0,
  "size": 20,
  "totalElements": 0,
  "totalPages": 0
}
```

Parâmetros de query padrão: `?page=0&size=20&sort=createdAt,desc` (com limite máximo de `size`, ex.: `100`).

---

## 4. Contrato de Erro Padrão (`ProblemDetail` — RFC 9457)

Todas as respostas `4xx` e `5xx` devem retornar `Content-Type: application/problem+json`:

```json
{
  "type": "https://api.exemplo.local/errors/business-rule-violation",
  "title": "Regra de negócio violada",
  "status": 422,
  "detail": "Não é possível cancelar um pedido já expedido.",
  "instance": "/api/v1/orders/ord-123/cancel",
  "code": "RN-004",
  "correlationId": "8f2c1a90-4a12-4c11-9d21-10f03e220001",
  "timestamp": "2026-11-20T14:00:00Z",
  "errors": [
    {
      "field": "status",
      "message": "Status atual EXPEDIDO não permite cancelamento."
    }
  ]
}
```

---

## 5. Documentação OpenAPI no Spring Boot

- Anote controllers com `@Tag`, `@Operation` e `@ApiResponses` via `springdoc-openapi` apenas o suficiente para contratos claros (evite poluir excessivamente classes de domínio).
- Exporte/valide o contrato OpenAPI gerado em `/v3/api-docs` e Swagger UI em `/swagger-ui.html` (ativo em perfil `local`).
- Ao alterar um contrato REST, atualize o refinamento técnico da história ou o documento de contrato correspondente.
