---
id: ADR-0008
titulo: "Gateway Central Stateless e Avaliação Assíncrona via Kafka"
status: aceita
data: 2026-12-25
epico: EP-008
historias: [US-025]
regras_negocio: [RN-007, RN-008, RN-013, RN-015, RN-017, RN-026]
---

# ADR-0008 — Gateway Central Stateless e Avaliação Assíncrona via Kafka

## Contexto
Sistemas consumidores precisam escolher entre baixa latência direta aos runtimes isolados, um ponto HTTP único simplificado sem acoplamento às URLs individuais de cada motor, ou processamento assíncrono em alto volume desacoplado via mensageria.

## Decisão
1. **Novo módulo stateless `decision-gateway` (`:8088`):**
   - Arquitetura hexagonal pura (`routing.domain`, `routing.application`, `routing.adapter.*`), **zero MongoDB, zero Kafka e zero `kie-dmn-core`**.
   - Roteamento composto via `RouteResolverPort` suportando mapa estático (`app.gateway.static-routes`) e descoberta DNS Kubernetes (`http://<engineKey>-runtime.<namespace>.svc.cluster.local:8081` e `-kie-runtime`).
   - Isolamento por `(engineType, engineKey)` usando `SimpleCircuitBreaker` e `SimpleRateLimiter` do `decision-core`, timeout configurável, `Redirect.NEVER` e propagação fiel de `X-Correlation-Id` e `X-Gateway-Target-Engine`.
   - Limite explícito de payload em `65.536` bytes (`413 PAYLOAD_TOO_LARGE`) e validação `kebab-case` (`RN-001`).
   - Mantém o acesso HTTP direto aos runtimes 100% operacional.
2. **Avaliação assíncrona nos runtimes (`engine-runtime` e `kie-engine-runtime`):**
   - Consumo em **competing consumers** (`plataforma-decisao.async-eval.<engineType>.<engineKey>`), distinto dos grupos *fan-out* de regras/conectores.
   - `autoStartup` controlado por `APP_ASYNC_EVALUATION_ENABLED` (default `false`).
   - Filtro estrito por `(engineType, engineKey)` (`RN-007`), deduplicação por `eventId` via `BoundedTtlCache` (`10.000` entradas / `10` min) e allowlist de `replyTopic` (`APP_ASYNC_ALLOWED_REPLY_TOPICS`).
   - Delega diretamente para `RuntimeEvaluationService` / `KieRuntimeEvaluationService`, herdando *Shadow/Champion-Challenger*, auditoria LGPD, `executionsLastMinute` e enriquecimento via conectores.

## Consequências
- **Positivas:** ponto único opcional com proteção contra *noisy neighbor*; escalabilidade horizontal real no consumo Kafka; zero impacto na pureza dos runtimes.
- **Trade-offs:** salto HTTP adicional mínimo no modo Gateway; deduplicação em memória limitada à janela TTL de 10 minutos por pod (para garantia global multi-réplica, `requestId` trafega na saída).
