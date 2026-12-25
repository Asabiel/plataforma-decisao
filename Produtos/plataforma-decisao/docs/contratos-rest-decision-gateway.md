# Contratos REST — `decision-gateway` (`:8088`)

Gateway HTTP central *stateless* de roteamento resiliente para runtimes isolados (`NATIVE` e `APACHE_KIE_DMN`) — **US-025 / RN-026 / ADR-0008**.

- **Base URL local:** `http://localhost:8088`
- **Persistência:** nenhuma (zero MongoDB, zero Kafka, zero lógica de decisão).
- **Headers propagados:** `X-Correlation-Id` (request e response) e `X-Gateway-Target-Engine` (`<engineType>:<engineKey>` na response).

## Endpoints

### `POST /api/v1/gateway/evaluate/{engineType}/{engineKey}`
Encaminha o corpo da requisição para `POST /api/v1/evaluate` do runtime correspondente.

- **Path params:**
  - `engineType`: `NATIVE` ou `APACHE_KIE_DMN` (case-insensitive).
  - `engineKey`: identificador `kebab-case` (`3..64` caracteres, `RN-001`).
- **Limites:** payload máximo `65.536` bytes.
- **Resposta `2xx/4xx/5xx`:** proxy fiel do status, `Content-Type` e corpo do runtime, acrescido de `X-Gateway-Target-Engine` e `X-Correlation-Id`.
- **Erros padronizados do Gateway (`ProblemDetail`):**
  - `400 INVALID_REQUEST` — `engineType` ou `engineKey` inválido.
  - `404 GATEWAY_ROUTE_NOT_FOUND` — rota não configurada (nem estática nem DNS K8s).
  - `413 PAYLOAD_TOO_LARGE` — payload acima de `65.536` bytes.
  - `429 RATE_LIMITED` — limite de taxa excedido para o motor.
  - `502 UPSTREAM_BAD_GATEWAY` — erro de conexão/IO com o runtime.
  - `503 CIRCUIT_OPEN` — *circuit breaker* aberto para o motor.
  - `504 GATEWAY_TIMEOUT` — timeout ao aguardar resposta do runtime.

### `GET /api/v1/gateway/routes`
Lista as rotas estáticas registradas e o estado atual do *circuit breaker* (`CLOSED` | `HALF_OPEN` | `OPEN`), sem expor segredos.

### Observabilidade
- `GET /actuator/health/liveness`
- `GET /actuator/health/readiness`
- `GET /actuator/prometheus` (métricas `plataforma_decisao_gateway_requests_total`, `plataforma_decisao_gateway_duration_seconds`, `plataforma_decisao_gateway_circuit_state`).
