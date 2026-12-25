---
id: US-027
epico: EP-008
titulo: "Gerenciar conectores de enriquecimento de dados pré-avaliação com cache e fallback"
status: concluida
prioridade: media
regras_negocio: [RN-007, RN-008, RN-013, RN-015, RN-028]
adrs: [ADR-0001, ADR-0002, ADR-0003, ADR-0009]
atualizado_em: 2026-12-25
tags: [historia, conectores, enriquecimento, cache, circuit-breaker, ssrf, ep-008]
---

# US-027 — Gerenciar conectores de enriquecimento de dados pré-avaliação com cache e fallback

> **História Evolutiva em 4 Camadas:** história em `backlog/` com Camadas 1 e 2 refinadas; aguardando Camada 3 (BDD via `garantir-qualidade`) para cumprir o DoR. Consulte [quality-gates.md](../../../../vault/04-qualidade/quality-gates.md).

---

## Camada 1 — Visão de Negócio (`criar-historia-negocio`)

### 1.1 Contexto e Valor de Negócio
Na prática, cada sistema consumidor precisa buscar previamente score interno, situação cadastral ou histórico de fraude em APIs externas antes de chamar o motor — duplicando lógica de timeout, cache, retentativa e fallback em dezenas de microsserviços.

Inspirado em **Provenir** e **Taktile**, esta história cria **Conectores Gerenciados de Enriquecimento HTTP/REST**, declarados no Portal e executados com segurança pelos runtimes antes da avaliação da regra — sem acoplar segredos ao banco e sem comprometer a resiliência (`RN-008`).

### 1.2 Narrativa da História
- **Como** Engenheiro de Plataforma / SRE (`PER-02`) e Analista de Regras de Negócio (`PER-01`)
- **Quero** cadastrar conectores HTTP/REST externos (com mapeamento de campos de entrada/saída, timeout, cache TTL e fallback) e vinculá-los a motores específicos
- **Para que** os motores enriqueçam automaticamente dados faltantes antes de avaliar regras, eliminando duplicação nos chamadores e controlando falhas de terceiros.

### 1.3 Regras de Negócio Vinculadas
*(Registradas em [regras-negocio.md](../../contexto/regras-negocio.md))*
- `RN-007`, `RN-013`, `RN-015`: Conectores são vinculados explicitamente por motor (`NATIVE` ou `APACHE_KIE_DMN`) e carregados em memória fora da avaliação.
- `RN-008`: Falha de conector externo respeita política explícita de fallback (`FAIL_OPEN_DEFAULT` ou `FAIL_CLOSED`) e nunca trava threads nem derruba o motor.
- `RN-028` *(proposta)*: Validação anti-SSRF obrigatória contra allowlist de hosts/esquema HTTPS, credenciais apenas por referência de segredo/env var (nunca em texto claro no MongoDB), timeout rígido, *circuit breaker*, cache TTL em memória e fallback explícito.

### 1.4 Critérios de Aceite de Negócio
- `CA-01` **Cadastro governado de conector:** `OPERATOR`/`ADMIN` cadastra conector com `connectorKey` (`kebab-case`), `baseUrl`, `pathTemplate`, `httpMethod` (`GET` | `POST`), `authType` (`NONE` | `BEARER_ENV` | `API_KEY_HEADER_ENV`), `secretEnvVarName` (apenas o **nome** da variável/segredo), `timeoutMs` (`50..3000`), `cacheTtlSeconds` (`0..3600`), `fallbackPolicy` (`FAIL_OPEN_DEFAULT` | `FAIL_CLOSED`), `defaultValues` (para `FAIL_OPEN_DEFAULT`) e mapeamentos `requestMapping` / `responseMapping`.
- `CA-02` **Proteção anti-SSRF e segredos:** URLs fora da allowlist `APP_CONNECTORS_ALLOWED_HOSTS`, com esquemas diferentes de `https` (salvo perfil `local`), ou apontando para loopback (`127.0.0.1`, `::1`), *link-local* / metadata (`169.254.169.254`) ou redes privadas são rejeitadas (`422 SSRF_POLICY_VIOLATION`). Valores de token/API key **nunca** são aceitos nem persistidos no MongoDB.
- `CA-03` **Vinculação e execução condicional nos runtimes:** Ao vincular conector ao motor (`outputField -> targetInputField`), o runtime executa o enriquecimento antes da avaliação **apenas quando** o campo alvo não vier preenchido no payload de entrada (evitando chamadas desnecessárias), reaproveitando cache em memória por chave derivada dos parâmetros enviados.
- `CA-04` **Timeout, *circuit breaker* e fallback:** Se o serviço externo estourar `timeoutMs`, retornar erro `5xx` ou o *circuit breaker* estiver aberto:
  - `FAIL_OPEN_DEFAULT`: injeta `defaultValues`, sinaliza aviso no metadado da resposta (`enrichmentWarnings[]`) e conclui a avaliação normalmente.
  - `FAIL_CLOSED`: aborta a avaliação devolvendo `503 ENRICHMENT_UNAVAILABLE` sem aplicar regras com dados incompletos.
- `CA-05` **Teste de conectividade controlado:** No Portal, é possível disparar teste pontual do conector (respeitando allowlist anti-SSRF e timeout) antes de vinculá-lo a um motor produtivo.

### 1.5 Escopo, Fora de Escopo e Dependências
- **Inclui:** catálogo `data_connectors`, allowlist anti-SSRF, distribuição via Kafka `connectors.updated.v1`, execução com cache TTL + *circuit breaker* + fallback nos runtimes `NATIVE` e `APACHE_KIE_DMN` e UI de gestão no Portal.
- **Não inclui (fora de escopo desta fatia):** adaptadores prontos de bureaus pagos (Serasa, Equifax, Plaid); execução de scripts arbitrários de transformação; autenticação OAuth2 Client Credentials dinâmica com rotação automática (evolução futura).
- **Dependências:** `US-005`, `US-013`, `US-017` e opcionalmente `US-021` (RBAC `OPERATOR`/`ADMIN`).

---

## Camada 2 — Refinamento Técnico / Engenharia de Software (`refinar-historia-tecnica`)

### 2.1 Análise de Impacto Arquitetural
- **Decisão Arquitetural / Nova ADR:** **criar `ADR-0009-conectores-enriquecimento-ssrf-resiliencia.md`** documentando a estratégia anti-SSRF (validação no cadastro + resolução DNS no runtime), referência externa de segredos, cache local *bounded* e execução pré-avaliação.
- **`decision-core` (`com.plataformadecisao.core.enrichment`):**
  - Value objects `ConnectorBinding`, `FallbackPolicy` (`FAIL_OPEN_DEFAULT`, `FAIL_CLOSED`), `EnrichmentOutcome` e `SsrfUrlValidator` (checagem pura de esquema/host/CIDRs reservados).
- **`control-plane` (novo pacote `com.plataformadecisao.controlplane.connector`):**
  - CRUD de `data_connectors`, teste de conectividade controlado e Outbox Relay publicando `plataforma-decisao.connectors.updated.v1`.
  - Validação `RN-003` integrada ao vínculo com motor (garante que campos mapeados batem com o contrato do motor).
- **`engine-runtime` & `kie-engine-runtime` (zero MongoDB):**
  - Novo adaptador `EnrichmentExecutorAdapter`:
    - Consumidor Kafka `connectors.updated.v1` + bootstrap `/api/v1/connectors?engineType=...&engineKey=...`.
    - Cache em memória *bounded* (ex.: Caffeine `maximumSize(10_000)` + `expireAfterWrite(ttl)`).
    - `CircuitBreaker` (`Resilience4j`) por `connectorKey` + timeout rígido via `java.net.http.HttpClient` sobre *Virtual Threads* (sem seguir redirects `3xx` para evitar bypass anti-SSRF!).
    - Lê credenciais exclusivamente de `System.getenv(secretEnvVarName)` (injetadas via Kubernetes `Secret`).
- **Frontend Angular (`apps/frontend/src/app/features/connectors/`):** rota lazy `/connectors` e seção de vínculos no detalhe dos motores.

### 2.2 Contratos REST (OpenAPI)

| Método e Rota | Request DTO / Query | Response (`2xx`) | Erros (`ProblemDetail`) | Idempotência |
| :--- | :--- | :--- | :--- | :--- |
| `POST /api/v1/connectors` | `{ connectorKey, name, baseUrl, pathTemplate, httpMethod, authType, secretEnvVarName?, timeoutMs, cacheTtlSeconds, fallbackPolicy, defaultValues, requestMapping, responseMapping }` | `201 Created` | `400`, `409 CONNECTOR_ALREADY_EXISTS`, `422 SSRF_POLICY_VIOLATION \| INVALID_CONNECTOR` | Não |
| `GET /api/v1/connectors` | Query: `page`, `size`, `search?` | `200 OK` (`PagedResponse<ConnectorResponse>`) | — | Sim (`GET`) |
| `PUT /api/v1/connectors/{connectorKey}` | DTO + `version` | `200 OK` | `404`, `409 OPTIMISTIC_LOCK_CONFLICT`, `422 SSRF_POLICY_VIOLATION` | Sim (otimista) |
| `DELETE /api/v1/connectors/{connectorKey}` | — | `204 No Content` | `404`, `409 CONNECTOR_IN_USE` | Sim |
| `POST /api/v1/connectors/{connectorKey}/test` | `{ sampleInput }` | `200 OK` (`{ status, latencyMs, mappedOutput?, warning? }`) | `404`, `422 SSRF_POLICY_VIOLATION`, `502`, `504` | Sim (read-only) |
| `PUT /api/v1/{base}/{engineKey}/connectors` *(base: `engines` \| `kie-engines`)* | `{ bindings: [{ connectorKey, order, enabled, fieldMappings }] }` | `200 OK` | `404`, `422 INVALID_BINDING` | Sim |
| `POST /api/v1/evaluate` *(runtimes)* | Inalterado | Campo aditivo opcional `enrichmentWarnings[]` | Novo `503 ENRICHMENT_UNAVAILABLE` (`FAIL_CLOSED`) | — |

### 2.3 Mensageria Kafka (KRaft)
- **Novo tópico:** `plataforma-decisao.connectors.updated.v1` (DLT: `*-dlt`).
- **Partition Key:** `connectorKey`.
- **Fan-out:** mesmo mecanismo `ADR-0004` nos runtimes, atualizando cache de definições de conectores e invalidando cache de respostas quando `configVersion` muda.

### 2.4 Modelagem MongoDB (`plataforma_decisao_db`)
- **Nova coleção `data_connectors`:**
  - Campos: `_id`, `connectorKey`, `name`, `baseUrl`, `pathTemplate`, `httpMethod`, `authType`, `secretEnvVarName`, `timeoutMs`, `cacheTtlSeconds`, `fallbackPolicy`, `defaultValues` (`Document`), `requestMapping`, `responseMapping`, `configVersion`, `dispatch` (`status`, `claimUntil`, `claimOwner`), `version` (`@Version`), `createdAt`, `updatedAt`.
  - Índices: `{ connectorKey: 1 }` (`unique: true`), `{ "dispatch.status": 1, "dispatch.claimUntil": 1 }`.
- **Coleções `engines` / `kie_engines`:** lista opcional `connectorBindings[]`.

### 2.5 Impacto Frontend Angular 22+
- **Rotas lazy:** `/connectors` (menu lateral para `OPERATOR`/`ADMIN`) e aba/seção *"Conectores de Enriquecimento"* nos detalhes de motor nativo e DMN.
- **Componentes (`OnPush`, `Signals`):** `ConnectorsListPageComponent`, `ConnectorFormDialogComponent` (com aviso explícito `"Informe apenas o nome da variável de ambiente/Secret"`), `ConnectorTestPanelComponent` e `EngineConnectorBindingsComponent`.
- **Estados de UX:** `loading`, `empty`, `testing`, `error` (`ProblemDetail`).

### 2.6 Requisitos Não Funcionais (Segurança, Performance, Observabilidade)
- **Segurança:** allowlist estrita de hosts + validação de IP pós-resolução DNS contra CIDRs privados/loopback/metadata + `redirect: NEVER` + zero segredos no MongoDB/Kafka/logs.
- **Performance:** cache Caffeine *bounded* (`maxSize=10_000`) + timeout rígido (`<= 3000ms`) + *circuit breaker* por conector + execução em paralelo de conectores independentes com mesmo `order`.
- **Observabilidade:** `plataforma_decisao_enrichment_requests_total` (`connectorKey`, `outcome: HIT|MISS|FALLBACK|ERROR`), `plataforma_decisao_enrichment_duration_seconds` e `plataforma_decisao_enrichment_circuit_state`.

### 2.7 Decomposição em Tarefas Técnicas
- [ ] **Backend Core:** Criar `SsrfUrlValidator`, `FallbackPolicy` e `ConnectorBinding` em `decision-core`.
- [ ] **Backend Control Plane:** Criar pacote `connector`, coleção `data_connectors`, Outbox `connectors.updated.v1`, rotas `/api/v1/connectors*` e `/connectors` em motores.
- [ ] **Backend Runtimes (`engine-runtime` + `kie-engine-runtime`):** Implementar consumidor/bootstrap de conectores, `EnrichmentExecutorAdapter` (Caffeine + `Resilience4j` + DNS anti-SSRF + `redirect: NEVER`) e `enrichmentWarnings[]` / `503 ENRICHMENT_UNAVAILABLE`.
- [ ] **Frontend Angular:** Criar feature `features/connectors/` e vinculação no detalhe de motores.
- [ ] **Testes Unitários / Mutação / Integração / E2E:** Unitários anti-SSRF (IPs privados, metadata, DNS rebinding, redirects), cache TTL, `FAIL_OPEN_DEFAULT`/`FAIL_CLOSED`; Testcontainers + mock HTTP (WireMock); PITest `>= 80%`; Vitest/StrykerJS `>= 75%`; Playwright E2E.
- [ ] **Documentação / ADR / Sync:** Criar `ADR-0009`, atualizar contratos REST, promover `RN-028` e atualizar `CHANGELOG.md`.

---

## Camada 3 — Qualidade e Casos de Teste BDD (`garantir-qualidade`)

```gherkin
# language: pt
Funcionalidade: Conectores gerenciados de enriquecimento pré-avaliação com cache e fallback

  Cenário: CT-01 Cadastro de conector válido com referência a segredo por variável de ambiente
    Dado um host permitido na allowlist de conectores
    Quando o operador cadastra um conector HTTPS com authType "BEARER_ENV" e secretEnvVarName "BUREAU_API_TOKEN"
    Então o conector é persistido sem armazenar valor de segredo e retorna HTTP 201 Created
    E um evento "connectors.updated.v1" é agendado via outbox

  Cenário: CT-02 Bloqueio anti-SSRF para URLs não permitidas, loopback, metadata ou path traversal
    Dado a política anti-SSRF ativa no cadastro, teste de conectividade e execução em runtime
    Quando uma URL usa esquema "http" em modo não-local, aponta para "127.0.0.1", "169.254.169.254", rede privada, host fora da allowlist ou contém ".."
    Então a operação é rejeitada com HTTP 422 "SSRF_POLICY_VIOLATION" sem realizar chamada externa

  Cenário: CT-03 Enriquecimento condicional com cache TTL nos runtimes
    Dado um conector vinculado ao motor mapeando "scoreExterno" para o campo de entrada "score"
    Quando o payload já informa "score"
    Então o conector não é invocado
    E quando "score" está ausente, o conector é chamado na primeira avaliação e reutilizado do cache TTL na segunda dentro da validade

  Cenário: CT-04 Fallback FAIL_OPEN_DEFAULT com aviso de enriquecimento
    Dado um conector com fallbackPolicy "FAIL_OPEN_DEFAULT" e defaultValues "{ score: 500 }"
    Quando a API externa falha com erro 5xx, timeout ou circuit breaker aberto
    Então o runtime injeta os valores default, adiciona aviso em "enrichmentWarnings" e conclui a avaliação normalmente

  Cenário: CT-05 Fallback FAIL_CLOSED interrompendo a avaliação
    Dado um conector com fallbackPolicy "FAIL_CLOSED"
    Quando a API externa está indisponível ou o circuit breaker está aberto
    Então o runtime aborta a avaliação devolvendo HTTP 503 "ENRICHMENT_UNAVAILABLE"

  Cenário: CT-06 Impedimento de exclusão de conector em uso e teste controlado de conectividade
    Dado um conector vinculado a pelo menos um motor
    Quando o operador tenta excluí-lo via DELETE "/api/v1/connectors/{connectorKey}"
    Então o control-plane rejeita com HTTP 409 "CONNECTOR_IN_USE"
    E o endpoint POST "/api/v1/connectors/{connectorKey}/test" permite validar conectividade respeitando Redirect.NEVER e timeout
```

### Matriz de Rastreabilidade (BDD -> Testes)

| Caso | Critério / RN | Camada Principal | Arquivo / Classe de Teste |
| :--- | :--- | :--- | :--- |
| `CT-01` | `CA-01`, `RN-028` | Unitário + Integração + Frontend + E2E | `ConnectorServicesTest`, `Onda3ScaleAnalyticsConnectorsIT`, `connectors.store.spec.ts`, `onda3-scale-analytics-connectors.spec.ts` |
| `CT-02` | `CA-02`, `RN-028` | Unitário + Integração | `EnrichmentCoreTest`, `ConnectorServicesTest`, `RuntimeOnda3Test`, `KieRuntimeOnda3Test` |
| `CT-03` | `CA-03`, `RN-007`, `RN-015`, `RN-028` | Unitário + Integração | `ResilienceCoreTest`, `RuntimeOnda3Test`, `KieRuntimeOnda3Test` |
| `CT-04` | `CA-04`, `RN-008`, `RN-028` | Unitário + Integração | `RuntimeOnda3Test`, `KieRuntimeOnda3Test` |
| `CT-05` | `CA-04`, `RN-008`, `RN-028` | Unitário + Integração | `RuntimeOnda3Test`, `KieRuntimeOnda3Test` |
| `CT-06` | `CA-05`, `RN-028` | Unitário + Integração + E2E | `ConnectorServicesTest`, `Onda3ScaleAnalyticsConnectorsIT`, `onda3-scale-analytics-connectors.spec.ts` |

---

## Camada 4 — Registro de Entrega e Sincronização (`escrever-documentacao`)

- **Status:** `concluida` (`2026-12-25`, Onda 3 — `EP-008`).
- **Principais entregas:**
  - `ConnectorHttpMethod`, `ConnectorAuthType`, `FallbackPolicy`, `ConnectorDefinition`, `ConnectorBinding`, `EnrichmentOutcome` e `SsrfUrlValidator` em `decision-core` (validação URL + IP pós-resolução DNS).
  - Pacote hexagonal `connector` no `control-plane` (`data_connectors`, CRUD anti-SSRF, `409 CONNECTOR_IN_USE`, `ConnectorBindingService` com validação `RN-003`, `ConnectorConnectivityTestService` `Redirect.NEVER`, `ConnectorOutboxRelay` -> `connectors.updated.v1`, RBAC `OPERATOR`/`ADMIN` em `OidcSecurityConfig`).
  - `EnrichmentService` / `KieEnrichmentService` e `ConnectorUpdatedKafkaListener` nos runtimes (`skip-if-present`, cache TTL bounded, `SimpleCircuitBreaker`, segredo por `System.getenv`, `FAIL_OPEN_DEFAULT` com `enrichmentWarnings[]` / `FAIL_CLOSED` `503 ENRICHMENT_UNAVAILABLE`).
  - Feature Angular lazy `features/connectors/` (`/connectors`) com aviso explícito de variável de ambiente/Secret e painel de teste de conectividade.
- **Verificação:** `Onda3ScaleAnalyticsConnectorsIT` green (incl. fix `@Version` `null` em `ConnectorManagementService.create()`), `control-plane` PITest **`80%`**, `engine-runtime` PITest **`80%`**, `kie-engine-runtime` PITest **`83%`**, StrykerJS `connectors` **`90.91%`** (`connectors-api.service.ts` `82.35%`, `connectors.store.ts` `93.88%`), Playwright E2E **`18/18`**.
- **Sincronização:** `ADR-0009`, `docs/contratos-rest-{control-plane,engine-runtime,kie-engine-runtime}.md`, `RN-028` (`ativa`), `README.md` e `CHANGELOG.md`.
