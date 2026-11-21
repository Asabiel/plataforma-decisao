---
tipo: explicacao-arquitetura
camada: docs-produto
projeto: plataforma-decisao
status: ativo
atualizado_em: 2026-11-21
tags: [decisoes, padroes, arquitetura, hexagonal, ddd, kafka, mongodb, angular, qualidade]
---

# Boas Decisões e Padrões Adotados — Plataforma Interna de Decisão

Este documento consolida, em uma única referência do quadrante **Explicação (Diátaxis)**, as principais decisões arquiteturais, padrões de engenharia, contratos de resiliência e práticas de qualidade adotadas ao longo das histórias `US-001` a `US-008` na **Plataforma Interna de Decisão** (`Produtos/plataforma-decisao/`).

---

## 1. Arquitetura Macro: Control Plane vs. Execution Plane (`ADR-0001`)

- **Reactor Maven Multi-Módulo (`decision-core`, `control-plane`, `engine-runtime`):**
  - **`decision-core` (Java 25 puro):** concentra Value Objects (`EngineKey`, `FieldType`, `EngineContract`), modelo de regras (`RuleDefinition`, `RuleContractValidator`), avaliador (`DecisionTableEvaluator`, `NumericValues`) e integridade (`RuleSnapshotChecksum` SHA-256), com **zero** dependências de Spring, Jackson, Jakarta ou BSON.
  - **`control-plane` (`:8080`, Spring Boot 4.2.0):** gerencia o ciclo de vida administrativo (cadastro, rascunhos, Sandbox, publicação imutável, Outbox e painel de topologia) e é o único dono do banco MongoDB (`plataforma_decisao_db`).
  - **`engine-runtime` (`:8081+`, Spring Boot 4.2.0):** template containerizável parametrizado por `ENGINE_KEY`, **sem dependência de MongoDB**, mantendo apenas snapshots em memória e avaliando requisições síncronas mesmo com o Portal fora do ar (`RN-008`).
- **Por que funcionou bem:** elimina qualquer *drift* entre o que o analista testa no **Sandbox** do Portal e o que roda em produção no **Execution Plane**, pois ambos executam exatamente a mesma biblioteca `decision-core`.

---

## 2. Arquitetura Hexagonal, Bounded Contexts e Evolução Segura

- **Separação estrita `domain` / `application` / `adapter` / `config`:**
  - *Control Plane* dividido em *bounded contexts* coesos: `engine`, `ruleset`, `sandbox`, `publication` e `topology`.
  - *Execution Plane* dividido em `evaluation` e `heartbeat`.
  - Auditoria contínua confirmou **`0` imports proibidos** (`org.springframework`, `tools.jackson`, `com.fasterxml`, `jakarta.`, `org.bson`) nos **117** arquivos Java verificados das camadas puras.
- **Proteção de Contratos (`RN-011`) via Port:**
  - `EngineContractCompatibilityPort` no módulo `engine` (implementada por `DraftEngineContractCompatibilityAdapter` no módulo `ruleset`) impede (`409 RN-011`) remoção ou mudança de `FieldType` de campos referenciados em rascunho (`DRAFT`) ativo, enquanto versões já publicadas preservam seu próprio `contractSnapshot` imutável.

---

## 3. Modelo Polimórfico de Regras, Precisão e Determinismo (`ADR-0002`)

- **Modelo Polimórfico Selado:** `RuleDefinition` é uma `sealed interface` em Java 25 (`permits DecisionTableDefinition`), despachada via *pattern matching* exaustivo. Novos formatos futuros (ex.: *Scorecard*, *Decision Tree*, *CEL*, *Rule Flow* ou subconjunto *DMN*) podem ser adicionados sem alterar Outbox, Kafka ou `engine-runtime`.
- **Precisão Numérica Absoluta (`RN-012`):** todos os campos `NUMBER` são normalizados para `BigDecimal` finito e comparados via `compareTo(...) == 0` (`NumericValues`), evitando imprecisões binárias (`0.300 == 0.30`, `500.000 == 500.0`) e persistidos como `Decimal128` no MongoDB.
- **Matriz Estrita `FieldType x ConditionOperator`:** impede operadores incompatíveis na edição (`422 INVALID_OPERATOR_FOR_TYPE`).
- **Semântica Determinística (`RN-004`, `RN-005`, `RN-009`):**
  - Combinação `AND` intralinha;
  - Campo opcional (`required = false`) ausente ou `null` avalia **toda** condição (inclusive `NOT_EQUALS`) para `false`;
  - *Hit Policies* `FIRST` e `PRIORITY` (desempate determinístico pela menor posição `order`);
  - Linhas desabilitadas (`enabled = false`) ignoradas com rastreabilidade (`SKIPPED_DISABLED`);
  - No máximo `1` linha *fallback* (`conditions` vazia); sem match e sem fallback retorna `200 OK` com `matched = false` e `defaultOutput` (`RN-009`).

---

## 4. Publicação Imutável, Embedded Outbox e Idempotência (`US-004`)

- **Compatibilidade Standalone + Replica Set sem Transações Multi-Documento:**
  - Em vez de depender de `@Transactional` multi-documento (indisponível em MongoDB standalone local), a publicação utiliza `findAndModify` atômico em `engines` (`$inc` em `publishedVersionSequence` + `$max` em `latestPublishedVersion`) e **Embedded Outbox** dentro do próprio documento `rule_snapshots` (`publicationDispatch`: `PENDING | SENT | FAILED` com `eventId` UUID fixo).
  - Relay imediato + varredura agendada (`PublicationOutboxScheduler`) garantem entrega *at-least-once* ao Kafka usando sempre o mesmo `eventId`, com `acks=all` e `enable.idempotence=true`.
- **Idempotência de API (`Idempotency-Key`):** coleção `idempotency_keys` com índice **TTL 24h**, retornando `200 OK` em *replay* idêntico ou `409 IDEMPOTENCY_CONFLICT` se o payload divergir.
- **Imutabilidade & Integridade (`RN-006`):** snapshots incluem SHA-256 canônico (`RuleSnapshotChecksum`) e rotas `PUT`/`PATCH`/`DELETE` em `/versions/{versionNumber}` respondem `405 Method Not Allowed`.

---

## 5. Distribuição Fan-Out Kafka, Hot-Reload e Autonomia (`US-005`)

- **Fan-Out Real por Instância (`ADR-0002`):** cada réplica `engine-runtime` consome `plataforma-decisao.rules.published.v1` com `group.id = plataforma-decisao.engine-runtime.<ENGINE_KEY>.<INSTANCE_ID>`, garantindo que **100% das réplicas** recebam a atualização sem competir por partições.
- **Isolamento e Idempotência sem Banco (`RN-007`):**
  - Descarta eventos de outros motores (`engineKey != ENGINE_KEY`);
  - Valida SHA-256 antes da troca;
  - Troca atômica e *lock-free* via `AtomicReference` (`InMemoryAtomicSnapshotStore`) com guarda estritamente monotônica (`incoming.versionNumber > activeVersion`) + cache LRU em memória de `1.000` `eventId`s.
- **Bootstrap Desacoplado & Resiliência:** `RuntimeStartupBootstrap` inicia após o listener Kafka com retry em background caso o Control Plane esteja fora, mantendo `/actuator/health` `UP` e respondendo `503 ENGINE_NOT_READY` até o primeiro snapshot válido; após carregado, funciona indefinidamente sem o Portal (`RN-008`).
- **DLT sem Explosão de Tópicos:** `DefaultErrorHandler` com backoff exponencial + `DeadLetterPublishingRecoverer` para `-dlt` (`rules.published.v1-dlt` e `runtime.heartbeat.v1-dlt`), evitando criação de múltiplos tópicos `-retry-*` por instância efêmera.

---

## 6. Observabilidade, Heartbeats e Topologia Reativa (`US-006`)

- **Convergência Pós-Reload (`ImmediateHeartbeatOnReloadHook`):** acoplado ao `SnapshotActivatedHookPort`, dispara heartbeat imediato ao concluir um *hot-reload* (convergência medida em milissegundos), além do agendador periódico (`HeartbeatScheduler`, padrão `10s`).
- **Autonomia Preservada (`RN-008`):** falhas no envio do heartbeat geram apenas log `WARN` e nunca impactam `POST /api/v1/evaluate`.
- **Persistência Monotônica & TTL (`runtime_instances`):** upsert condicional (`lastHeartbeatAt <= incoming.timestamp`) descartando eventos fora de ordem sem coleção auxiliar, combinado a índice **TTL 24h (`86400s`)**.
- **Estados Ortogonais em Tempo de Leitura (`RN-010`):** conectividade (`ONLINE`/`OFFLINE`, limite inclusivo `30s`) e sincronia (`SYNCHRONIZED`/`OUT_OF_SYNC` [`DEFASADA`]/`NO_PUBLISHED_VERSION`) calculadas sobre `Clock` injetável, mais gauges Micrometer (`plataforma_decisao_instances_online`, `offline`, `out_of_sync`).

---

## 7. Contratos HTTP, Segurança e Conformidade LGPD

- **Erros Padronizados RFC 9457 (`ProblemDetail`):** `application/problem+json` com `code`, `correlationId`, `timestamp` UTC e lista `errors[{field, message}]` propagada ponta a ponta até o interceptor Angular (`problemDetailInterceptor`).
- **Rastreabilidade (`X-Correlation-Id`):** gerado ou preservado via `CorrelationIdFilter` (MDC no backend) e `correlationIdInterceptor` (frontend).
- **Proteção de Payload & LGPD:** limite de `65.536` bytes (`64 KB`) em `POST /api/v1/evaluate`, **zero** logging de `input`/`output` de decisão nos logs do runtime, virtual threads habilitadas e massas de exemplo 100% sintéticas (`US-007`).

---

## 8. Padrões de Frontend Angular 22.3.0 (`apps/frontend/`)

- **Arquitetura *Feature-First* & Moderna:** módulos isolados (`engines`, `rules`, `sandbox`, `versions`, `topology`) usando exclusivamente **Standalone Components**, **Zoneless Change Detection**, **Signals** (`computed`, `signal`), **`ChangeDetectionStrategy.OnPush`** (`22/22` componentes, `0` padrões legados) e fluxo `@if`/`@for` com `track`.
- **UX de Negócio & Acessibilidade (WCAG AA):**
  - Sincronização bidirecional entre **Formulário Dinâmico** e **Editor JSON** no Sandbox;
  - Preservação de estado de edição diante de falhas `409`/`422`;
  - Diálogos com *focus trap*, fechamento via `Esc` e regiões `aria-live="polite"`;
  - Limpeza determinística de timers de *polling* via `DestroyRef` (`AutoRefreshControlsComponent`).

---

## 9. Engenharia de Qualidade e Entrega Orientada a Evidências (`US-001`..`US-008`)

- **SDLC em 4 Camadas com Gates DoR/DoD:** Negócio (`CA` + `RN-XXX`) -> Refinamento Técnico -> BDD Gherkin (DoR) -> Código + Testes -> Qualidade (Mutação + Integração + E2E) -> Documentação & Sync do Cofre (DoD).
- **Pirâmide Completa com Infra Real:**
  - **Backend (`.\mvnw.cmd verify`):** **`223/223`** testes (`210` unitários/`@WebMvcTest` + `13` Testcontainers ITs com `mongo:8` e `apache/kafka:4.2.2` reais); PITest **`83%` (`decision-core`), `86%` (`control-plane`), `90%` (`engine-runtime`)**.
  - **Frontend:** **`87/87`** testes Vitest (`37` arquivos), StrykerJS (**`77,78%`** em `features/topology/`, **`89,72%`** em `features/versions/`, baseline **`82,99%`**) e **`10/10`** Playwright E2E (mock e live backend).
- **Validação E2E Orientada a Negócio (`US-007` + `US-008`):** coleção de `3` domínios (`17` cenários) executada em comando único (`executar-e2e-us007.ps1`) gerando automaticamente **Quadro de desempenho**, **Resultado da execução** (`34/34` Sandbox + Runtime) e **Vídeo da navegação no Portal** (`navegacao-portal.webm`).

---

## 10. Evoluções Naturais Sobre Esta Base

1. **Novos formatos amigáveis ao negócio sobre `RuleDefinition`:** *Scorecards* visuais (com política estilo `COLLECT SUM`), faixas `[a..b]` (*unary tests*) e composição simples em etapas (*Rule Flow* / *DRD* simplificado).
2. **Avaliação Assíncrona em Streaming (`EP-002`):** consumo/produção de eventos no `engine-runtime` via tópicos Kafka (`input.v1` -> `evaluated.v1`).
3. **Governança Avançada:** *maker-checker* (aprovação em 2 etapas), RBAC substituindo `X-Actor-Id` e *rollback* explícito de snapshots publicados.

---

### Documentos Relacionados
- [ADR-0001 — Arquitetura Multi-Módulo](../contexto/adrs/ADR-0001-arquitetura-multimodulo-control-execution-plane.md)
- [ADR-0002 — Modelo Polimórfico, Outbox, Fan-Out e Topologia](../contexto/adrs/ADR-0002-modelo-regras-outbox-fanout-runtime.md)
- [Catálogo de Regras de Negócio (`RN-001`..`RN-012`)](../contexto/regras-negocio.md)
- [arquitetura-componentes.drawio](./arquitetura-componentes.drawio)
