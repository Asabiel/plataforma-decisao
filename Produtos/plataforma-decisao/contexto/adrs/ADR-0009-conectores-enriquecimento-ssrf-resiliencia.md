---
id: ADR-0009
titulo: "Conectores Gerenciados de Enriquecimento com Anti-SSRF e Resiliência"
status: aceita
data: 2026-12-25
epico: EP-008
historias: [US-027]
regras_negocio: [RN-003, RN-007, RN-008, RN-013, RN-015, RN-028]
---

# ADR-0009 — Conectores Gerenciados de Enriquecimento com Anti-SSRF e Resiliência

## Contexto
Sistemas chamadores frequentemente duplicam integrações com APIs externas (timeout, cache, retentativa, fallback) antes de invocar motores de decisão. Expor chamadas HTTP configuráveis no Control Plane e nos runtimes traz riscos de SSRF, vazamento de credenciais e latência em cascata.

## Decisão
1. **Validação pura anti-SSRF em `decision-core` (`SsrfUrlValidator`):**
   - Aplicada no cadastro, no teste de conectividade (`/test`) e na execução em runtime (incluindo verificação pós-resolução DNS contra DNS rebinding).
   - Bloqueia esquemas não-HTTPS (exceto loopback quando `APP_CONNECTORS_ALLOW_HTTP_LOCAL=true`), userinfo embutido, fragmentos, `..`/`\\`/`//` no path, hosts fora da allowlist (`APP_CONNECTORS_ALLOWED_HOSTS`), loopback, link-local/`169.254.169.254`, CGNAT, multicast e redes privadas IPv4/IPv6.
   - Clientes HTTP configurados com `Redirect.NEVER` para impedir bypass por redirecionamento `3xx`.
2. **Segredos exclusivamente por referência:**
   - MongoDB e Kafka armazenam apenas `secretEnvVarName` (`^[A-Z][A-Z0-9_]{1,63}$`). O valor do token/API key é lido exclusivamente via `System.getenv(...)` em runtime.
3. **Execução pré-avaliação nos runtimes (`EnrichmentService` / `KieEnrichmentService`):**
   - Definições em memória atualizadas via tópico `plataforma-decisao.connectors.updated.v1` (com invalidação de cache quando `configVersion` muda).
   - *Skip-if-present*: evita chamada externa quando os campos-alvo já estão presentes no payload.
   - Cache LRU TTL bounded (`10.000` entradas), `SimpleCircuitBreaker` isolado por conector e políticas explícitas `FAIL_OPEN_DEFAULT` (aplica `defaultValues` e registra `enrichmentWarnings[]`) ou `FAIL_CLOSED` (`503 ENRICHMENT_UNAVAILABLE`).
   - Vínculos nativos validados contra `inputFields` do contrato do motor (`RN-003`).

## Consequências
- **Positivas:** elimina lógica duplicada nos consumidores; proteção robusta contra SSRF e vazamento de segredos; degradação controlada sob falhas externas.
- **Trade-offs:** chamadas síncronas externas adicionam latência quando há cache miss (mitigado por `timeoutMs <= 3000ms` e cache TTL).
