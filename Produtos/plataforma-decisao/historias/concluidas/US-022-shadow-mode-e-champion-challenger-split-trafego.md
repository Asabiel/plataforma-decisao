---
id: US-022
epico: EP-007
titulo: "Executar experimentos em Shadow Mode e Champion/Challenger com split de tráfego"
status: concluida
prioridade: alta
regras_negocio: [RN-006, RN-007, RN-008, RN-013, RN-015, RN-022, RN-023]
adrs: [ADR-0001, ADR-0002, ADR-0003, ADR-0006]
atualizado_em: 2026-12-25
tags: [historia, shadow-mode, champion-challenger, experimentacao, split-trafego, ep-007]
---

# US-022 — Executar experimentos em Shadow Mode e Champion/Challenger com split de tráfego

> **História Evolutiva em 4 Camadas:** história em `backlog/` com Camadas 1 e 2 refinadas; aguardando Camada 3 (BDD via `garantir-qualidade`) para cumprir o DoR. Consulte [quality-gates.md](../../../../vault/04-qualidade/quality-gates.md).

---

## Camada 1 — Visão de Negócio (`criar-historia-negocio`)

### 1.1 Contexto e Valor de Negócio
Testes sintéticos no Sandbox e suítes de regressão garantem correção lógica conhecida, mas não revelam o comportamento real de uma nova política diante da distribuição imprevisível de dados produtivos. Em crédito, fraude e precificação, virar `100%` do tráfego de uma só vez representa alto risco financeiro.

Inspirado em **FICO Platform**, **Taktile** e **Experian PowerCurve**, esta história permite validar uma versão candidata (`Challenger`) lado a lado com a estável (`Champion`), primeiro em **Shadow Mode** (risco zero) e depois em **Champion/Challenger** (split percentual determinístico) até a promoção segura para `100%`.

### 1.2 Narrativa da História
- **Como** Analista de Regras de Negócio (`PER-01`) e Engenheiro de Plataforma / SRE (`PER-02`)
- **Quero** ativar experimentos `SHADOW` ou `SPLIT` (`Champion`/`Challenger`) entre duas versões publicadas de um motor, acompanhar divergências e promover a `Challenger` para `100%` (ou encerrar o experimento) sem downtime
- **Para que** eu valide novas políticas com dados reais de produção controlando estritamente a exposição ao risco.

### 1.3 Regras de Negócio Vinculadas
*(Registradas em [regras-negocio.md](../../contexto/regras-negocio.md))*
- `RN-006`, `RN-007`: Ambas as variantes (`Champion` e `Challenger`) são versões publicadas imutáveis do mesmo `engineKey`.
- `RN-008`, `RN-015`: Execução `SHADOW` é assíncrona/não-bloqueante e nunca degrada a resposta `Champion`; ambas as versões DMN são pré-compiladas no momento do carregamento da política (nunca na requisição).
- `RN-013`: Suportado igualmente para `NATIVE` e `APACHE_KIE_DMN`.
- `RN-022` *(proposta — quando ativo)*: Ativação de experimento em motor com `fourEyesRequired = true` exige aprovação 4-olhos.
- `RN-023` *(proposta)*: No máximo `1` experimento ativo por motor; `SHADOW` sempre devolve `Champion`; `SPLIT` (`1..99%`) roteia deterministicamente por hash de `routingKey`; promoção encerra o experimento tornando a `Challenger` ativa para `100%`.

### 1.4 Critérios de Aceite de Negócio
- `CA-01` **Configuração e unicidade de experimento:** Permite configurar `1` experimento ativo por motor (`mode: SHADOW | SPLIT`, `championVersion`, `challengerVersion != championVersion`, `challengerPercentage` em `1..99` para `SPLIT`, e `routingKeyField` opcional). Tentativa de criar segundo experimento ativo retorna conflito (`409`).
- `CA-02` **Modo Sombra (`SHADOW`):** O runtime retorna **sempre** a decisão da `Champion`. A `Challenger` executa em segundo plano (pool assíncrono limitado) sem adicionar latência bloqueante; falhas ou saturação do pool descartam a execução sombra apenas com contador de descarte (`RN-008`). Divergências entre as duas decisões são registradas e exibidas no Portal.
- `CA-03` **Modo Champion/Challenger (`SPLIT`):** O runtime roteia deterministicamente requisições com mesma `routingKey` para a mesma variante (usando hash consistente `0..99 < challengerPercentage`); quando `routingKey` não for enviada, utiliza o `correlationId`/geração uniforme. A resposta indica `ruleVersion` efetivamente usada e `variant` (`CHAMPION` | `CHALLENGER`).
- `CA-04` **Ajuste dinâmico, promoção e encerramento:** Permite ajustar percentual do `SPLIT`, **encerrar** voltando `100%` para `Champion` ou **promover** `Challenger` para `100%` (gerando/atualizando referência ativa sem derrubar os containers).
- `CA-05` **Compatibilidade com CAS monotônico e `US-021`:** Enquanto um experimento está ativo, novas publicações comuns não atropelam o experimento silenciosamente (ou exigem encerrar/atualizar o experimento explicitamente). Em motores com `fourEyesRequired = true`, ativar/promover `SPLIT` exige aprovação 4-olhos (`202 Accepted`).

### 1.5 Escopo, Fora de Escopo e Dependências
- **Inclui:** política de experimentos (`SHADOW`/`SPLIT`), carregamento simultâneo dual-version nos runtimes (`NATIVE` e `APACHE_KIE_DMN`), comparação assíncrona de divergências e painel de acompanhamento no Portal.
- **Não inclui (fora de escopo desta fatia):** múltiplos challengers simultâneos (`> 1`); otimização automática de tráfego (multi-armed bandit); cálculo financeiro de payback/inadimplência.
- **Dependências:** `US-004`, `US-005`, `US-012`, `US-013`, `US-017` e integração opcional com `US-021` (`fourEyesRequired`) e `US-024` (tag `variant` no audit log).

---

## Camada 2 — Refinamento Técnico / Engenharia de Software (`refinar-historia-tecnica`)

### 2.1 Análise de Impacto Arquitetural
- **Decisão Arquitetural / Nova ADR:** **criar `ADR-0006-experimentos-shadow-champion-challenger.md`** documentando a arquitetura dual-snapshot nos runtimes sem MongoDB, *bounded async executor* para Shadow Mode e consistência entre `rules.published.v1` e `experiments.policy.v1`.
- **`decision-core` (`com.plataformadecisao.core.experiment`):**
  - `ExperimentMode` (`SHADOW`, `SPLIT`), `DecisionVariant` (`CHAMPION`, `CHALLENGER`, `SHADOW`), `ExperimentPolicy` (`experimentId`, `engineType`, `engineKey`, `mode`, `championVersion`, `challengerVersion`, `challengerPercentage`, `routingKeyField`, `policyVersion`, `status`).
  - `DeterministicTrafficSplitter`: hash Murmur/SHA-256 truncado determinístico sobre `routingKey` mapeado em `0..99`.
- **`control-plane` (novo pacote `com.plataformadecisao.controlplane.experiment`):**
  - CRUD e ciclo de vida (`ACTIVATE`, `UPDATE_PERCENTAGE`, `PROMOTE`, `STOP`).
  - Outbox Relay publicando `plataforma-decisao.experiments.policy.v1` (partição por `engineType:engineKey`).
  - Consumidor Kafka de `plataforma-decisao.experiments.shadow.v1` persistindo sumário de divergências em `shadow_comparisons` (sem PII em texto puro, reutilizando política de mascaramento de `US-024` quando configurada).
  - Promoção: publica snapshot `vN+1` reaproveitando a semântica imutável de `RN-019` (mesmo `checksumSha256` da `challengerVersion`, `releaseNotes: "Promoção do experimento ..."`, `promotedFromExperimentId` e `rollbackOfVersion` preenchido quando `challengerVersion < latestPublishedVersion`) e emite política `STOPPED`, garantindo convergência 100% compatível com o CAS monotônico dos runtimes!
- **`engine-runtime` & `kie-engine-runtime` (zero MongoDB):**
  - `InMemoryAtomicSnapshotStore` / `InMemoryAtomicKieSnapshotStore`: mantém `AtomicReference<ActiveExperimentSlot>` com ambos os snapshots (`champion` + `challenger` já pré-compilado) e `ConcurrentHashMap<Integer, Snapshot>` limitado às 2 versões necessárias.
  - Consumidor Kafka adicional para `experiments.policy.v1`; se a versão alvo ainda não estiver em memória, realiza fetch HTTP sob demanda em `/api/v1/{base}/{engineKey}/versions/{v}` (fora do caminho de avaliação) e só ativa o slot quando ambas as versões estiverem prontas/pré-compiladas (`RN-015`).
  - `ShadowEvaluationDispatcher`: `ExecutorService` com fila limitada (ex.: `ArrayBlockingQueue(2048)` + `DiscardPolicy` incrementando `shadow_dropped_total`) para garantir zero impacto na latência/memória da chamada principal (`RN-008`). Execuções `SHADOW` em background **não** incrementam `executionsLastMinute` (`RN-017`), que contabiliza apenas a avaliação principal concluída do cliente.
  - Campos aditivos em `POST /api/v1/evaluate`: request aceita `routingKey` opcional (fallback para `input[routingKeyField]`); response adiciona `variant` (`CHAMPION` | `CHALLENGER`).
- **Frontend Angular (`apps/frontend/src/app/features/experiments/`):** rotas lazy `/engines/:engineKey/experiments` e `/kie-engines/:engineKey/experiments`.

### 2.2 Contratos REST (OpenAPI)

| Método e Rota | Request DTO / Query | Response (`2xx`) | Erros (`ProblemDetail`) | Idempotência |
| :--- | :--- | :--- | :--- | :--- |
| `GET /api/v1/{base}/{engineKey}/experiments/active` | — | `200 OK` (`ExperimentResponse` + métricas) ou `204 No Content` | `404` | Sim (`GET`) |
| `GET /api/v1/{base}/{engineKey}/experiments` | Query: `page`, `size` | `200 OK` (`PagedResponse<ExperimentSummary>`) | `404` | Sim (`GET`) |
| `POST /api/v1/{base}/{engineKey}/experiments` | `{ mode, championVersion, challengerVersion, challengerPercentage?, routingKeyField? }` | `201 Created` ou `202 Accepted` (`fourEyesRequired`) | `400`, `404 SNAPSHOT_NOT_FOUND`, `409 EXPERIMENT_ALREADY_ACTIVE`, `422 INVALID_EXPERIMENT_CONFIG` | Sim (`Idempotency-Key`) |
| `PATCH /api/v1/{base}/{engineKey}/experiments/{id}` | `{ challengerPercentage, version }` | `200 OK` | `404`, `409 OPTIMISTIC_LOCK_CONFLICT`, `422` | Sim (otimista) |
| `POST /api/v1/{base}/{engineKey}/experiments/{id}/promote` | `{ reason? }` | `200 OK` (nova versão `vN+1` promovida) ou `202 Accepted` (4-olhos) | `404`, `409 INVALID_STATE` | Sim (`Idempotency-Key`) |
| `POST /api/v1/{base}/{engineKey}/experiments/{id}/stop` | `{ reason? }` | `200 OK` | `404`, `409 INVALID_STATE` | Sim (estado terminal) |
| `GET /api/v1/{base}/{engineKey}/experiments/{id}/divergences` | Query: `page`, `size`, `onlyDivergent?` | `200 OK` (`PagedResponse<ShadowComparisonResponse>`) | `404` | Sim (`GET`) |
| `POST /api/v1/evaluate` *(runtimes)* | Campo opcional `routingKey` | Campo aditivo `variant` (`CHAMPION` \| `CHALLENGER`) | Inalterados | — |

### 2.3 Mensageria Kafka (KRaft)
- **Novos tópicos:**
  - `plataforma-decisao.experiments.policy.v1` (DLT: `*-dlt`) — *partition key:* `<engineType>:<engineKey>` (fan-out nos runtimes usando mesma estratégia de `ADR-0004`, com `policyVersion` monotônico).
  - `plataforma-decisao.experiments.shadow.v1` (DLT: `*-dlt`) — *partition key:* `<engineType>:<engineKey>` (produzido pelos runtimes em `SHADOW` somente quando houver divergência ou amostragem configurada `SHADOW_SAMPLE_RATE`).
- **Idempotência:** controle por `eventId` LRU nos runtimes e `_id = comparisonId` (UUID gerado no runtime) no MongoDB do `control-plane`.

### 2.4 Modelagem MongoDB (`plataforma_decisao_db`)
- **Coleção `experiment_policies`:**
  - Campos: `_id`, `engineType`, `engineKey`, `mode` (`SHADOW`|`SPLIT`), `status` (`ACTIVE`|`PROMOTED`|`STOPPED`), `championVersion`, `challengerVersion`, `challengerPercentage`, `routingKeyField`, `policyVersion`, `dispatch` (`status`, `claimUntil`, `claimOwner`), `createdBy`, `approvedBy`, `createdAt`, `endedAt`, `version` (`@Version`).
  - Índices: `{ engineType: 1, engineKey: 1, status: 1 }` (**índice único parcial** `status: "ACTIVE"`), `{ "dispatch.status": 1, "dispatch.claimUntil": 1 }`.
- **Coleção `shadow_comparisons`:**
  - Campos: `_id`, `experimentId`, `engineType`, `engineKey`, `decisionId`, `championVersion`, `challengerVersion`, `divergent` (`Boolean`), `championSummary` (`Document`), `challengerSummary` (`Document`), `diffFields[]`, `championTimeMs`, `challengerTimeMs`, `occurredAt`.
  - Índices: `{ experimentId: 1, divergent: 1, occurredAt: -1 }`, `{ occurredAt: 1 }` (**TTL `30` dias** configurável).

### 2.5 Impacto Frontend Angular 22+
- **Rotas lazy:** `/engines/:engineKey/experiments` e `/kie-engines/:engineKey/experiments`.
- **Componentes (`OnPush`, `Signals`):** `ExperimentActiveCardComponent` (barra visual `Champion %` vs `Challenger %`, taxa de divergência em `SHADOW`), `CreateExperimentDialogComponent`, `DivergenceTableComponent` (diff rápido de saída mascarada) e botões `Ajustar %`, `Promover Challenger` e `Encerrar`.
- **Integração Topologia:** badge discreto `EXP: SHADOW` ou `EXP: 90/10` no card do motor em `/topology` e `/kie-engines/topology`.

### 2.6 Requisitos Não Funcionais (Segurança, Performance, Observabilidade)
- **Segurança & LGPD:** `shadow_comparisons` nunca armazena campos sensíveis em texto puro (reaproveita máscara LGPD); `SHADOW` nunca pode exfiltrar exceções da `Challenger` para o cliente.
- **Performance:** overhead síncrono `< 0.2 ms` no `SHADOW` (apenas submissão em `ArrayBlockingQueue` não-bloqueante); pré-compilação da `Challenger` DMN fora do request path (`RN-015`).
- **Observabilidade:** `plataforma_decisao_experiment_requests_total` (`engineKey`, `variant`, `mode`), `plataforma_decisao_shadow_divergences_total` e `plataforma_decisao_shadow_dropped_total`.

### 2.7 Decomposição em Tarefas Técnicas
- [x] **Backend Domain/Application:** Adicionar `experiment` em `decision-core` (`DeterministicTrafficSplitter`) e no `control-plane` (ciclo de vida, índice parcial único `ACTIVE`, promoção imutável `vN+1` compatível com `RN-006`).
- [x] **Backend Runtimes (`engine-runtime` + `kie-engine-runtime`):** Dual-snapshot em memória, consumidor `experiments.policy.v1` com bootstrap de versão alvo, `ShadowEvaluationDispatcher` bounded e produtor `experiments.shadow.v1`.
- [x] **Backend Adapters (Web/Mongo/Kafka):** Expor rotas `/experiments*`, Outbox Relay com *claim* distribuído (`US-017`) e consumidor de divergências gravando `shadow_comparisons` (TTL `30d`).
- [x] **Frontend Angular:** Criar feature `features/experiments/` e badges de experimento ativo nos cards da topologia.
- [x] **Testes Unitários / Mutação / Integração / E2E:** Testes do splitter determinístico e descartes do pool shadow; Testcontainers (`mongo:8` + `apache/kafka:4.2.2`) validando `SHADOW` (sempre devolve `Champion`) e `SPLIT`; PITest `>= 80%`; Vitest/StrykerJS `>= 75%`; Playwright E2E cobrindo criação, divergência e promoção.
- [x] **Documentação / ADR / Sync:** Criar `ADR-0006`, atualizar contratos REST e `CHANGELOG.md`, promover `RN-023`.

---

## Camada 3 — Qualidade e Casos de Teste BDD (`garantir-qualidade`)

```gherkin
Funcionalidade: Experimentos em Shadow Mode e Champion/Challenger com split de tráfego

  Cenário: CT-01 - Impedir segundo experimento ativo no mesmo motor (RN-023)
    Dado que o motor "credito-pf" já possui um experimento ativo em modo "SHADOW"
    Quando o analista tenta criar outro experimento para o mesmo motor
    Então a criação deve ser rejeitada com conflito "409 EXPERIMENT_ALREADY_ACTIVE"
    E o experimento original deve permanecer ativo sem alterações

  Cenário: CT-02 - Modo Shadow retorna sempre Champion e não degrada se Challenger falhar ou saturar (RN-008, RN-023)
    Dado que o motor "credito-pf" possui experimento "SHADOW" com Champion v1 e Challenger v2
    Quando uma avaliação síncrona é executada enquanto o pool assíncrono está saturado ou a Challenger lança falha
    Então a resposta ao cliente deve conter o resultado exato da versão "v1" e variant "CHAMPION"
    E nenhuma exceção da Challenger deve ser propagada ao chamador
    E o contador de descartes "shadow_dropped_total" deve refletir o descarte quando o pool saturar

  Esquema do Cenário: CT-03 - Split determinístico por chave de roteamento (RN-023)
    Dado que o motor possui experimento "SPLIT" com Champion v1, Challenger v2 e challengerPercentage igual a <percentual>
    Quando múltiplas avaliações são enviadas com a mesma routingKey "<routingKey>"
    Então todas as avaliações com a mesma routingKey devem selecionar consistentemente a mesma variante
    E a resposta deve informar a ruleVersion efetivamente executada e o campo variant

    Exemplos:
      | percentual | routingKey   |
      | 1          | cliente-001  |
      | 50         | cliente-abc  |
      | 99         | cliente-999  |

  Cenário: CT-04 - Ajuste dinâmico de percentual com controle otimista
    Dado que existe um experimento "SPLIT" ativo na versão de controle 0
    Quando o analista ajusta challengerPercentage de 10 para 25 informando version 0
    Então o percentual é atualizado para 25 e um novo policyVersion é publicado via outbox
    E uma tentativa concorrente com version 0 deve ser rejeitada com "409 OPTIMISTIC_LOCK_CONFLICT"

  Cenário: CT-05 - Promoção gera versão imutável vN+1 e exige 4-olhos quando configurado (RN-006, RN-019, RN-022)
    Dado que existe experimento ativo com Champion v1 e Challenger v2
    Quando o analista promove a Challenger em um motor sem exigência 4-olhos
    Então uma nova versão publicada imutável vN+1 é criada com o mesmo checksum da Challenger e promotedFromExperimentId preenchido
    E o experimento é encerrado com status "PROMOTED" e política atualizada enviada aos runtimes
    Mas se o motor exigir fourEyesRequired a solicitação deve retornar "202 Accepted" aguardando aprovador distinto

  Cenário: CT-06 - Bloquear publicação comum enquanto experimento estiver ativo (CA-05)
    Dado que o motor possui experimento ativo
    Quando um autor tenta publicar diretamente um novo rascunho no motor
    Então a publicação deve ser bloqueada com "409 ACTIVE_EXPERIMENT_CONFLICT"

  Cenário: CT-07 - Suporte simétrico para motores NATIVE e APACHE_KIE_DMN (RN-013, RN-015)
    Dado que existe um motor DMN "credito-dmn" com duas versões publicadas
    Quando um experimento "SHADOW" é ativado para o motor DMN
    Então ambas as versões DMN são pré-compiladas fora do caminho síncrono de avaliação
    E as divergências são registradas sem PII em texto puro
```

### Matriz de Rastreabilidade (`RN <-> CA <-> CT <-> Camada de Teste`)

| Regra | Critério | Cenário | Camada de Teste |
| :--- | :--- | :--- | :--- |
| `RN-023` | `CA-01` | `CT-01` | Unitário + Testcontainers (`Onda2ExperimentationExplainabilityIT`) |
| `RN-008`, `RN-023` | `CA-02` | `CT-02` | Unitário (`engine-runtime` / `kie-engine-runtime`) |
| `RN-023` | `CA-03` | `CT-03` | Unitário (`decision-core` `DeterministicTrafficSplitter`) + Runtime |
| `RN-023` | `CA-04` | `CT-04` | Unitário + Testcontainers + Playwright E2E |
| `RN-006`, `RN-019`, `RN-022` | `CA-04`, `CA-05` | `CT-05` | Unitário + Testcontainers + Playwright E2E |
| `RN-023` | `CA-05` | `CT-06` | Unitário + Testcontainers |
| `RN-013`, `RN-015` | `CA-01..CA-04` | `CT-07` | Unitário (`kie-engine-runtime`) + Playwright E2E |

---

## Camada 4 — Registro de Entrega e Sincronização (`escrever-documentacao`)

- **Data de conclusão:** `2026-12-25`
- **Status:** `concluida` (`RN-023` promovida para `ativa` em `regras-negocio.md`; `ADR-0006` aceita)
- **Evidências reais verificadas:**
  - **Pureza hexagonal:** `HEXAGONAL_PURITY_OK (0 violations)` em `decision-core` e `control-plane/.../{domain,application}`.
  - **Reactor Maven (`.\mvnw.cmd verify` com Testcontainers `mongo:8` + `apache/kafka:4.2.2`):** **`456/456`** (`0` falhas, `0` erros, `0` skips) — `decision-core`: `84`; `control-plane`: `249` unitários/`@WebMvcTest` + `22` ITs (incl. `Onda2ExperimentationExplainabilityIT` e `TopologyControlPlaneIT`); `engine-runtime`: `50` + `1` IT; `kie-engine-runtime`: `49` + `1` IT.
  - **PITest (`>= 80%`, sem exclusões):** `decision-core` **`81%`** (`666/825`, linha `95%`), `control-plane` **`80%`** (`1124/1405`, linha `97%`, força `83%`), `engine-runtime` **`86%`** (`111/129`, linha `100%`, `0` noCov), `kie-engine-runtime` **`85%`** (`135/159`, linha `100%`, `0` noCov).
  - **Frontend Angular 22+:** Vitest `70/70` arquivos / `180/180` testes; `ng build` Initial `301.15 kB` (`82.58 kB` gzip); StrykerJS Onda 2 **`83.80%`** (`experiments.store.ts` `84.21%`, `experiment.model.ts` `90.91%`, `0` sem cobertura); Playwright E2E `17/17` (incluindo `e2e/onda2-experimentation-explainability.spec.ts`).
  - **Smoke live & cleanup:** `control-plane` `/actuator/health` `UP` (`kieDmn 10.2.0`, `mongo`), `/api/v1/engines`, `/api/v1/audit/decisions`, `/api/v1/topology` -> `HTTP 200`; `docker compose down` (sem `-v`) e `ALL_PORTS_FREE`.
- **Docs sincronizados:** `ADR-0006`, `regras-negocio.md`, `contratos-rest-control-plane.md`, `contratos-rest-engine-runtime.md`, `contratos-rest-kie-engine-runtime.md`, `README.md`, `CHANGELOG.md`, `EP-007` e `estado-sessao.md`.
