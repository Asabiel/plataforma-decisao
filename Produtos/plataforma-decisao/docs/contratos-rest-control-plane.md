---
tipo: referencia-contrato-rest
camada: docs-produto
projeto: plataforma-decisao
status: ativo
atualizado_em: 2026-11-20
tags: [rest, openapi, control-plane, engines, problem-detail]
---

# Referência de Contratos REST — Control Plane (`:8080`)

Documentação de referência (quadrante **Referência — Diátaxis**) dos contratos HTTP/REST expostos pelo módulo `control-plane` (`Produtos/plataforma-decisao/apps/backend/control-plane`).

- **Base URL local:** `http://localhost:8080`
- **OpenAPI 3.1 JSON (perfil `local`):** `http://localhost:8080/v3/api-docs`
- **Swagger UI (perfil `local`):** `http://localhost:8080/swagger-ui.html`
- **Healthcheck Actuator:** `http://localhost:8080/actuator/health`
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

### Tipos Permitidos no Contrato (`FieldType`)
- `STRING`
- `NUMBER`
- `BOOLEAN`
- `LIST`

---

## 3. Catálogo de Erros (`ProblemDetail` — RFC 9457)

Todas as respostas de erro utilizam `Content-Type: application/problem+json` com as extensões `code`, `correlationId`, `timestamp` (UTC ISO-8601) e `errors` (`[{ field, message }]`).

| Status HTTP | `code` | Gatilho |
| :--- | :--- | :--- |
| `400 Bad Request` | `VALIDATION_ERROR` | Falha de Bean Validation, JSON malformado, `FieldType` inválido ou parâmetros de paginação fora do intervalo (`page < 0`, `size < 1` ou `size > 100`). |
| `404 Not Found` | `ENGINE_NOT_FOUND` | `engineKey` informado em `GET` ou `PUT /api/v1/engines/{engineKey}` não existe. |
| `409 Conflict` | `RN-001` | Tentativa de cadastrar `engineKey` já existente na coleção `engines` (`idx_engines_engine_key_unique`). |
| `409 Conflict` | `OPTIMISTIC_LOCK_CONFLICT` | Versão (`version`) enviada no `PUT /api/v1/engines/{engineKey}` diverge do `@Version` atual no MongoDB. |
| `409 Conflict` | `RN-011` | Alteração de contrato remove ou muda o `FieldType` de campo referenciado por rascunho (`DRAFT`) ativo (`EngineContractCompatibilityPort`). |
| `422 Unprocessable Entity` | `RN-001` | `engineKey` fora do padrão `kebab-case` (`^[a-z0-9]+(?:-[a-z0-9]+)*$`) ou tamanho fora de `3..64`. |
| `422 Unprocessable Entity` | `RN-002` | Lista `inputFields` ou `outputFields` vazia (`< 1`) ou acima do limite (`> 50`). |
| `422 Unprocessable Entity` | `DUPLICATE_CONTRACT_FIELD` | Nomes de campos duplicados (*case-insensitive*) na mesma lista de entrada ou de saída. |
| `422 Unprocessable Entity` | `INVALID_CONTRACT_FIELD` | Nome de campo fora do padrão `^[a-zA-Z][a-zA-Z0-9_]{0,63}$` ou descrição acima de `255` caracteres. |
