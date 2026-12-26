---
id: US-025
epico: EP-008
titulo: "Suportar avaliação assíncrona via Kafka e Gateway central stateless de roteamento"
status: concluida
prioridade: media
regras_negocio: [RN-007, RN-008, RN-013, RN-015, RN-017, RN-026]
adrs: [ADR-0001, ADR-0002, ADR-0003, ADR-0004, ADR-0008]
atualizado_em: 2026-12-25
tags: [historia, kafka, async, gateway, roteamento, escalabilidade, ep-008]
---

# US-025 — Suportar avaliação assíncrona via Kafka e Gateway central stateless de roteamento

> **História Evolutiva em 4 Camadas:** história em `backlog/` com Camadas 1 e 2 refinadas; aguardando Camada 3 (BDD via `garantir-qualidade`) para cumprir o DoR. Consulte [quality-gates.md](../../../../vault/04-qualidade/quality-gates.md).

---

## Camada 1 — Visão de Negócio (`criar-historia-negocio`)

### 1.1 Contexto e Valor de Negócio
Os dois itens já listados como evolução futura em [visao-produto.md](../../contexto/visao-produto.md) — **execução assíncrona via Kafka (`input.v1 → evaluated.v1`)** e **Gateway central de roteamento** — tornam a plataforma pronta para cenários de alto volume desacoplados e reduzem o esforço de integração de novos sistemas consumidores que não querem conhecer a URL individual de cada motor.

Inspirado na arquitetura API-first e orientada a eventos de **GoRules** e **Provenir**, esta história adiciona ambos os canais **sem remover o acesso REST direto aos containers isolados**.

### 1.2 Narrativa da História
- **Como** Sistema Consumidor (`PER-03`) e Engenheiro de Plataforma / SRE (`PER-02`)
- **Quero** enviar pedidos de decisão de forma assíncrona via Kafka (recebendo o resultado em tópico de saída) ou via um Gateway HTTP central único (`/api/v1/gateway/evaluate/{engineType}/{engineKey}`)
- **Para que** eu escolha entre baixa latência direta, ponto único simplificado ou processamento em lote orientado a eventos, mantendo isolamento real entre motores.

### 1.3 Regras de Negócio Vinculadas
*(Registradas em [regras-negocio.md](../../contexto/regras-negocio.md))*
- `RN-007`: Cada runtime processa exclusivamente mensagens do seu próprio `ENGINE_KEY` e `engineType`.
- `RN-008`, `RN-015`: Mesma lógica de avaliação em memória (sem MongoDB nos runtimes nem no gateway).
- `RN-013`: Segregação explícita por `engineType` (`NATIVE` | `APACHE_KIE_DMN`).
- `RN-017`: Avaliações concluídas (síncronas diretas, via gateway ou assíncronas via Kafka) contabilizam em `executionsLastMinute`.
- `RN-026` *(proposta)*: Consumo assíncrono idempotente por `eventId` com DLT para payloads inválidos; Gateway estritamente *stateless* preservando `X-Correlation-Id` e sem desabilitar acesso direto aos containers.

### 1.4 Critérios de Aceite de Negócio
- `CA-01` **Avaliação assíncrona via Kafka (`NATIVE` e `APACHE_KIE_DMN`):** Quando `APP_ASYNC_EVALUATION_ENABLED=true`, o runtime consome `decisions.input.v1` em consumer group **compartilhado por motor** (`<prefix>.async.<engineType>.<engineKey>` — diferente do fan-out de regras!), avalia apenas mensagens destinadas ao seu `(engineType, engineKey)` e publica o resultado em `decisions.evaluated.v1` preservando `correlationId`, `requestId` e `replyTopic` opcional.
- `CA-02` **Idempotência e DLT:** Mensagens duplicadas com o mesmo `eventId` não re-emitem resultados duplicados dentro da janela de deduplicação; payloads malformados ou que violem o contrato do motor são encaminhados imediatamente para `decisions.input.v1-dlt` com código de erro explícito.
- `CA-03` **Gateway central *stateless*:** Novo serviço `decision-gateway` expõe `POST /api/v1/gateway/evaluate/{engineType}/{engineKey}` e encaminha a chamada para o `Service`/endpoint configurado do motor correspondente (via mapa configurável / descoberta Kubernetes DNS `http://<engineKey>-runtime.<namespace>.svc.cluster.local:8080`), propagando `X-Correlation-Id`, status HTTP e `ProblemDetail`.
- `CA-04` **Proteção e isolamento no Gateway:** O Gateway aplica timeout por motor, *circuit breaker* isolado por `(engineType, engineKey)` (para que um motor lento não derrube outros!) e rate limit configurável; não contém lógica de regras nem dependência de MongoDB.
- `CA-05` **Convivência pacífica:** Chamadas diretas aos endpoints individuais dos runtimes continuam funcionando de forma idêntica.

### 1.5 Escopo, Fora de Escopo e Dependências
- **Inclui:** consumidor/produtor assíncrono Kafka nos dois runtimes, novo módulo Maven `decision-gateway` com Dockerfile e manifestos Kustomize, roteamento + *circuit breaker* isolado e documentação de contratos.
- **Não inclui (fora de escopo desta fatia):** orquestração de múltiplos motores em sequência/saga (BPMN); autenticação mTLS/API Key por consumidor no gateway (coberta por Ingress/IdP externo ou evolução futura).
- **Dependências:** `US-005`, `US-013`, `US-016` e `US-017` (padrão Kustomize / probes / graceful shutdown).

---

## Camada 2 — Refinamento Técnico / Engenharia de Software (`refinar-historia-tecnica`)

### 2.1 Análise de Impacto Arquitetural
- **Decisão Arquitetural / Nova ADR:** **criar `ADR-0008-gateway-central-e-avaliacao-assincrona-kafka.md`** registrando o novo módulo `decision-gateway` (zero MongoDB, `Resilience4j` por motor), a distinção entre consumer group *fan-out* (regras) vs *competing consumers* (comandos de avaliação) e a convenção de tópicos.
- **Novo módulo Maven `apps/backend/decision-gateway` (Java 25 + Spring Boot 4.2.0 + *Virtual Threads*):**
  - **Zero MongoDB, zero `kie-dmn-core`.**
  - Roteamento dinâmico via `RouteResolverPort` com 2 adaptadores: `StaticMapRouteResolverAdapter` (local/Compose via env/ConfigMap) e `KubernetesDnsRouteResolverAdapter` (K8s multi-nó).
  - Resiliência com `CircuitBreaker` + `TimeLimiter` isolados por chave `<engineType>:<engineKey>`.
  - Probes `liveness`/`readiness`, `server.shutdown: graceful`, `/actuator/prometheus`, `Dockerfile` endurecido (`UID/GID 10001`) e manifestos `infra/k8s/base/decision-gateway/`.
- **`engine-runtime` & `kie-engine-runtime`:**
  - Novo adaptador de entrada `adapter/in/messaging/AsyncEvaluationKafkaListener` (desabilitado por default ou ativável via `APP_ASYNC_EVALUATION_ENABLED=false|true`, para não abrir consumer extra sem necessidade).
  - Consumer group **compartilhado** entre réplicas do mesmo motor: `plataforma-decisao.async-eval.<engineType>.<engineKey>` (garante balanceamento horizontal real com HPA!).
  - **Nota de compatibilidade (`US-022`/`US-024`/`US-027`/`US-028`):** o listener assíncrono delega exatamente para o mesmo serviço de avaliação usado por `POST /api/v1/evaluate`, herdando automaticamente *Shadow Mode*/*Champion-Challenger*, trilha de auditoria LGPD, enriquecimento via conectores e inferência ML.
- **Ponto crítico de roteamento Kafka (`RN-007`):** para evitar que um motor `motor-A` consuma e desperdice mensagens de `motor-B`, suportar **tanto** tópico compartilhado com filtro rápido (default simples) **quanto** tópico dedicado por motor `plataforma-decisao.decisions.input.<engineKey>.v1` (configurável por `APP_KAFKA_TOPICS_DECISIONS_INPUT`).

### 2.2 Contratos REST (OpenAPI)

| Método e Rota | Serviço | Request DTO | Response (`2xx`) | Erros (`ProblemDetail`) | Idempotência |
| :--- | :--- | :--- | :--- | :--- | :--- |
| `POST /api/v1/gateway/evaluate/{engineType}/{engineKey}` *(`engineType`: `NATIVE` \| `APACHE_KIE_DMN`)* | `decision-gateway` (`:8088` local) | Mesmo payload de `POST /api/v1/evaluate` (`input`, `decisionNames?`, `routingKey?`) | `200 OK` (proxy fiel + header `X-Gateway-Target-Engine`) | `400`, `404 GATEWAY_ROUTE_NOT_FOUND`, `422`, `429 RATE_LIMITED`, `502`, `503 ENGINE_NOT_READY \| CIRCUIT_OPEN`, `504 GATEWAY_TIMEOUT` | Não |
| `GET /api/v1/gateway/routes` *(opcional/admin)* | `decision-gateway` | — | `200 OK` (lista rotas registradas sem segredos) | — | Sim (`GET`) |
| `GET /actuator/health/{liveness,readiness}` | `decision-gateway` | — | `200 OK` | `503` | Sim (`GET`) |

### 2.3 Mensageria Kafka (KRaft)
- **Novos tópicos:**
  - Entrada: `plataforma-decisao.decisions.input.v1` (ou dedicado por motor via env; DLT: `*-dlt`).
  - Saída: `plataforma-decisao.decisions.evaluated.v1` (DLT: `*-dlt`).
- **Partition Key:** `<engineType>:<engineKey>:<routingKey|correlationId>`.
- **Envelope entrada (`1.0`):** `{ eventId, eventType: "plataforma-decisao.decisions.evaluate.requested", eventVersion: "1.0", occurredAt, source, correlationId, aggregateId: requestId, payload: { engineType, engineKey, routingKey?, decisionNames?, input, replyTopic? } }`.
- **Envelope saída (`1.0`):** `{ eventId, eventType: "plataforma-decisao.decisions.evaluate.completed", eventVersion: "1.0", occurredAt, source, correlationId, aggregateId: requestId, payload: { requestId, decisionId, engineType, engineKey, ruleVersion, variant, matched, outputs, evaluationTimeMs } }`.
- **Idempotência:** cache LRU/TTL por `eventId` (janela `10` min, `10.000` chaves; em produção multi-réplica, `requestId` também trafega na saída para deduplicação ponta a ponta).
- **Nota sobre `replyTopic`:** validado contra allowlist `APP_ASYNC_ALLOWED_REPLY_TOPICS` para impedir injeção arbitrária de tópico.

### 2.4 Modelagem MongoDB (`plataforma_decisao_db`)
- **Nenhuma alteração nem nova coleção** (tanto `decision-gateway` quanto o fluxo assíncrono dos runtimes permanecem 100% livres de MongoDB).

### 2.5 Impacto Frontend Angular 22+
- **Rotas:** nenhuma nova rota.
- **UI (melhoria pontual):** na página de detalhe de motores nativos e DMN, exibir bloco *"Endpoints de Integração"* com snippet `curl` tanto direto quanto via Gateway (`POST /api/v1/gateway/evaluate/{engineType}/{engineKey}`) e nomes dos tópicos Kafka assíncronos.

### 2.6 Requisitos Não Funcionais (Segurança, Performance, Observabilidade)
- **Segurança:** allowlist estrita de `engineKey` (`RN-001`) evitando *path traversal*/SSRF no `decision-gateway`; allowlist de `replyTopic` no fluxo Kafka; limite `64 KB` de payload; LGPD sem logar `input`/`output`.
- **Performance:** overhead adicionado pelo `decision-gateway` `< 3 ms` p95 usando `RestClient`/`HttpClient` sobre *Virtual Threads* com pool HTTP persistente; *circuit breaker* por motor protege contra *noisy neighbor*.
- **Observabilidade:** `plataforma_decisao_gateway_requests_total` (`engineType`, `engineKey`, `status`), `plataforma_decisao_gateway_duration_seconds`, `plataforma_decisao_gateway_circuit_state` e `plataforma_decisao_async_evaluations_total` (`engineType`, `outcome`).

### 2.7 Decomposição em Tarefas Técnicas
- [x] **Backend Novo Módulo `decision-gateway`:** Scaffold Maven hexagonal, `RouteResolverPort` (`StaticMap` + `K8sDns`), `Resilience4j` por motor, `CorrelationIdFilter`, `ProblemDetail`, probes, `Dockerfile` e Kustomize `base/decision-gateway/`.
- [x] **Backend Runtimes (`engine-runtime` + `kie-engine-runtime`):** Implementar `AsyncEvaluationKafkaListener` + produtor `decisions.evaluated.v1` + deduplicação `eventId` + allowlist `replyTopic` + contador `executionsLastMinute`.
- [x] **Frontend Angular:** Adicionar painel copiável de endpoints (Direto, Gateway e Kafka) nos detalhes de motor nativo e DMN.
- [x] **Testes Unitários / Mutação / Integração:** Testes de *circuit breaker*, timeout, SSRF/`engineKey` inválido e allowlist `replyTopic`; Testcontainers `apache/kafka:4.2.2` validando fluxo `input.v1 -> evaluated.v1` e DLT; PITest `>= 80%`; `kubectl kustomize` e `docker build`.
- [x] **Documentação / ADR / Sync:** Criar `ADR-0008`, novo `docs/contratos-rest-decision-gateway.md`, atualizar `contratos-rest-*.md`, promover `RN-026` e atualizar `CHANGELOG.md`.

---

## Camada 3 — Qualidade e Casos de Teste BDD (`garantir-qualidade`)

```gherkin
# language: pt
Funcionalidade: Avaliação assíncrona via Kafka e Gateway central stateless de roteamento

  Cenário: CT-01 Avaliação assíncrona de comando válido no runtime correto
    Dado um runtime ativo com engineType "NATIVE" e engineKey "motor-credito" e consumo assíncrono habilitado
    Quando um evento válido "plataforma-decisao.decisions.evaluate.requested" destinado a "NATIVE:motor-credito" é publicado em "plataforma-decisao.decisions.input.v1"
    Então o runtime avalia o payload em memória
    E publica "plataforma-decisao.decisions.evaluate.completed" em "plataforma-decisao.decisions.evaluated.v1" preservando "correlationId" e "requestId"

  Cenário: CT-02 Isolamento e deduplicação por eventId no consumo assíncrono
    Dado um evento já processado com eventId "evt-001" para "NATIVE:motor-credito"
    Quando o mesmo eventId "evt-001" é reentregue ou chega um evento para outro motor "NATIVE:outro-motor"
    Então o runtime não republica resultado duplicado e ignora mensagens de outros motores

  Cenário: CT-03 Rejeição de payload inválido ou replyTopic fora da allowlist
    Dado uma lista permitida de replyTopics configurada no runtime
    Quando um evento possui payload malformado ou informa replyTopic fora da allowlist
    Então o evento não é encaminhado para o tópico indevido
    E o erro é registrado/direcionado para DLT com motivo explícito

  Cenário: CT-04 Roteamento HTTP pelo decision-gateway preservando correlationId e header de destino
    Dado uma rota registrada no decision-gateway para "NATIVE" e "motor-credito"
    Quando o consumidor envia POST "/api/v1/gateway/evaluate/NATIVE/motor-credito" com "X-Correlation-Id"
    Então o gateway encaminha a requisição ao runtime correspondente sem persistência em MongoDB
    E devolve a resposta com o header "X-Gateway-Target-Engine" e o mesmo "X-Correlation-Id"

  Cenário: CT-05 Isolamento por circuit breaker e timeout no decision-gateway
    Dado dois motores distintos registrados no gateway ("motor-lento" e "motor-saudavel")
    Quando "motor-lento" excede o timeout configurado repetidamente abrindo seu circuit breaker
    Então chamadas para "motor-lento" retornam HTTP 503 "CIRCUIT_OPEN" rapidamente
    E chamadas para "motor-saudavel" continuam retornando HTTP 200 normalmente

  Cenário: CT-06 Validação de engineKey, tamanho de payload e rota inexistente no gateway
    Dado o decision-gateway em execução
    Quando o consumidor envia engineKey inválido, payload acima de 65536 bytes ou rota não cadastrada
    Então o gateway retorna HTTP 400, 413 ou 404 com ProblemDetail padronizado sem acessar URLs externas arbitrárias
```

### Matriz de Rastreabilidade (BDD -> Testes)

| Caso | Critério / RN | Camada Principal | Arquivo / Classe de Teste |
| :--- | :--- | :--- | :--- |
| `CT-01` | `CA-01`, `RN-007`, `RN-017`, `RN-026` | Unitário + Integração | `RuntimeOnda3Test`, `KieRuntimeOnda3Test`, `Onda3ScaleAnalyticsConnectorsIT` |
| `CT-02` | `CA-02`, `RN-007`, `RN-026` | Unitário + Integração | `RuntimeOnda3Test`, `KieRuntimeOnda3Test` |
| `CT-03` | `CA-02`, `RN-026` | Unitário + Integração | `RuntimeOnda3Test`, `KieRuntimeOnda3Test` |
| `CT-04` | `CA-03`, `CA-05`, `RN-013`, `RN-026` | Unitário + WebMvc + IT + E2E | `GatewayRoutingServiceTest`, `GatewayControllerTest`, `DecisionGatewayIT`, `onda3-scale-analytics-connectors.spec.ts` |
| `CT-05` | `CA-04`, `RN-008`, `RN-026` | Unitário + Integração | `GatewayRoutingServiceTest`, `DecisionGatewayIT` |
| `CT-06` | `CA-03`, `CA-04`, `RN-001`, `RN-026` | WebMvc + Integração | `GatewayControllerTest`, `DecisionGatewayIT` |

---

## Camada 4 — Registro de Entrega e Sincronização (`escrever-documentacao`)

- **Status:** `concluida` (`2026-12-25`, Onda 3 — `EP-008`).
- **Principais entregas:**
  - Novo módulo stateless `apps/backend/decision-gateway` (`:8088`, zero MongoDB/Kafka/KIE) com `GatewayRoutingService`, `CompositeRouteResolverAdapter` (mapa estático + DNS K8s), `JdkHttpUpstreamClientAdapter` (`Redirect.NEVER`), `SimpleCircuitBreaker`/`SimpleRateLimiter` isolados por motor, `Dockerfile` e manifestos Kustomize `infra/k8s/base/decision-gateway/`.
  - Consumo assíncrono Kafka em `engine-runtime` (`AsyncEvaluationService` / `AsyncEvaluationKafkaListener`) e `kie-engine-runtime` (`KieAsyncEvaluationService` / `KieAsyncEvaluationKafkaListener`) com grupo compartilhado, filtro `RN-007`, deduplicação `eventId` (`10.000` / `10` min) e allowlist de `replyTopic`.
  - Bloco *"Endpoints de Integração"* (Gateway, Runtime direto e tópicos Kafka) em `engine-detail.page.html` e `kie-engine-detail.page.html`.
- **Verificação:** `decision-gateway` PITest **`93%`** (`62/67`, linha `100%`), `engine-runtime` PITest **`80%`** (`167/208`), `kie-engine-runtime` PITest **`83%`** (`198/239`), `.\mvnw.cmd verify` **`489/489`** (`0` falhas/skips), smoke live `decision-gateway` `:8088` `/actuator/health` `200 UP` e `/api/v1/gateway/routes` `200`.
- **Sincronização:** `ADR-0008`, `docs/contratos-rest-decision-gateway.md`, `docs/contratos-rest-{engine-runtime,kie-engine-runtime}.md`, `RN-026` (`ativa`), `README.md` e `CHANGELOG.md`.
