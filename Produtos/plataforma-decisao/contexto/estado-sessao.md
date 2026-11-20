---
tipo: checkpoint-sessao
camada: contexto-projeto
projeto: plataforma-decisao
status: ativo
atualizado_em: 2026-11-20
tags: [sessao, checkpoint, retomada, plataforma-decisao, us-001]
---

# Estado da Sessão e Checkpoint — Plataforma Interna de Decisão

> **Como retomar na próxima sessão:** abra uma nova conversa limpa e peça ao agente para ler este arquivo (`Produtos/plataforma-decisao/contexto/estado-sessao.md`) antes de continuar o desenvolvimento.

---

## 1. Resumo do Que Já Foi Concluído

### Cofre Global e Organização Multiprojetos
- Cofre de Contexto modular em `vault/`, roteador raiz [AGENTS.md](../../../AGENTS.md), habilidades em `.agents/skills/`, infraestrutura Docker em [docker-compose.yml](../../../infra/local/docker-compose.yml) e isolamento de projetos em [Produtos/README.md](../../../Produtos/README.md).

### Projeto Ativo: `plataforma-decisao` (`Produtos/plataforma-decisao/`)
- **Contexto de Negócio:** [visao-produto.md](./visao-produto.md), [personas.md](./personas.md), [glossario-dominio.md](./glossario-dominio.md), [regras-negocio.md](./regras-negocio.md) (`RN-001` a `RN-012`).
- **Épicos:** [EP-001](./epicos/EP-001-portal-parametrizacao-regras.md) e [EP-002](./epicos/EP-002-runtime-isolado-sincrono-observabilidade.md).
- **ADRs do Projeto:** [ADR-0001](./adrs/ADR-0001-arquitetura-multimodulo-control-execution-plane.md) (Reactor Maven multi-módulo `decision-core`, `control-plane`, `engine-runtime`) e [ADR-0002](./adrs/ADR-0002-modelo-regras-outbox-fanout-runtime.md) (`aceita` — modelo polimórfico de regras, Embedded Outbox, fan-out Kafka e topologia reativa).
- **Histórias:**
  - `US-001` em [historias/em-desenvolvimento/](../historias/em-desenvolvimento/US-001-cadastrar-motor-decisao.md) (`status: em-desenvolvimento`, Camadas 1, 2 e 3 + `CT-13` `RN-011` + DoR completo, e tarefas `T1`–`T3` backend + `T4` frontend concluídas).
  - `US-002` a `US-006` em `historias/backlog/` (`status: backlog`) com **Fase 1 (Negócio) e Fase 2 (Refinamento Técnico — Camada 2) concluídas e alinhadas** (`RN-001`..`RN-012`), pendentes apenas da Fase 3 (BDD / DoR).

### Backend da `US-001` Concluído e Validado (`Produtos/plataforma-decisao/apps/backend/`)
- **Reactor & Wrapper:** `pom.xml` pai (`spring-boot-starter-parent:4.2.0`, Java 25, `springdoc:3.2.1`, `pitest-maven:1.30.2`, `pitest-junit5-plugin:1.2.3`), `mvnw`, `mvnw.cmd`.
- **Módulo `decision-core` (100% Java 25 puro):**
  - Produção (`com.plataformadecisao.core.engine`): `EngineKey`, `FieldType`, `InputFieldDefinition`, `OutputFieldDefinition`, `EngineContract`, `ContractFieldValidation`, `InvalidEngineKeyException`, `InvalidEngineContractException`.
  - Testes (`27` testes passando): `EngineKeyTest` (`16`), `EngineContractTest` (`11`).
  - **PITest `decision-core`:** Line Coverage `68/70 (97%)`, Mutation Score `31/32 (97%)`, `0` mutantes sem cobertura.
- **Módulo `control-plane` (Spring Boot 4.2.0, Arquitetura Hexagonal):**
  - `domain/`, `application/`, `adapter/out/persistence/`, `config/` e `adapter/in/web/` completos — incluindo `EngineController` (`/api/v1/engines`: `POST`, `GET` paginado, `GET /{engineKey}`, `PUT /{engineKey}`), `EngineContractCompatibilityPort` + `IncompatibleContractChangeException` (`RN-011`), `GlobalExceptionHandler` (`ProblemDetail` RFC 9457), `CorrelationIdFilter`, `EngineWebMapper` e DTOs `record`.
  - Testes unitários e `@WebMvcTest` (`77` testes passando): `DecisionEngineTest` (`18`), `ListEnginesQueryTest` (`11`), `EngineManagementServiceTest` (`14`), `MongoEngineRepositoryAdapterTest` (`8`), `EngineControllerTest` (`26`).
  - **PITest `control-plane`:** Line Coverage `134/134 (100%)`, Mutation Score `71/72 (99%)`, `0` mutantes sem cobertura.
  - **Integração Testcontainers:** `EngineControlPlaneIT.java` implementado e compilado (valida índices MongoDB 8, jornada `CT-01`->`CT-02`->`CT-03`, `CT-06`, `CT-10` e `ProblemDetail`); execução via `./mvnw.cmd verify` pendente apenas de ambiente com Docker ativo.
  - **Pureza Hexagonal & Empacotamento:** `0` imports proibidos (`org.springframework`, `tools.jackson`, `com.fasterxml`, `jakarta.`) em `decision-core/src/main/java` e `control-plane/.../engine/{domain,application}`; `.\mvnw.cmd package -DskipTests` concluído com `BUILD SUCCESS`.
  - Documentação atualizada em [apps/backend/README.md](../apps/backend/README.md).

### Frontend Angular 22.3.0 da `US-001` Concluído (`Produtos/plataforma-decisao/apps/frontend/`)
- **Workspace & Config:** Angular `22.3.0` (Standalone, Zoneless, `@angular/build`, Vitest `5.x`, TypeScript `strict: true` + `strictTemplates: true`), `proxy.conf.json` (`/api` -> `http://localhost:8080`) e `stryker.config.json`.
- **Núcleo & Compartilhado (`src/app/core/`, `src/app/shared/`):**
  - `ProblemDetail` + `ProblemDetailError` + `normalizeHttpError()` (RFC 9457), `correlationIdInterceptor` (`X-Correlation-Id`), `problemDetailInterceptor`, `LayoutShellComponent` e `ProblemDetailAlertComponent`.
- **Feature `features/engines/`:**
  - `engine.model.ts`, `EnginesApiService`, `EnginesStore` (Signals), `EngineStatusBadgeComponent`, `EngineTableComponent`, `ContractFieldsEditorComponent` (entrada/saída com duplicidade *case-insensitive* e acessibilidade), `EngineListPageComponent`, `EngineDetailPageComponent`, `EngineFormPageComponent` (criação e edição com `engineKey` `readonly` e preservação de formulário em erros) e `engines.routes.ts`.
- **Qualidade & Auditoria Frontend (Fase 5 Concluída):**
  - `npm.cmd test`: `13` arquivos, `40` testes Vitest passando (`0` falhas, `0` skips).
  - `npm.cmd run build`: build de produção concluído sem erros (`3.619 s`).
  - `npm.cmd run test:mutation` (StrykerJS `10.1.1` com `@analogjs/vite-plugin-angular`, `vitest.config.ts` e `tsconfig.json`, sem excluir módulos `core/`, `shared/` ou `features/engines/`): **88,10%** *mutation score* (`444` mortos, `60` sobreviventes, `0` sem cobertura; mínimo exigido: `>= 75%`).
  - `npm.cmd run test:e2e` (Playwright `1.65.1` em Chromium com POM `e2e/pages/engines.page.ts` e mock stateful em `e2e/support/mock-engines-api.ts`, compatível com `$env:E2E_LIVE_BACKEND='true'`): `2` testes passando (`CT-01 -> CT-02 -> CT-03 -> CT-12` com `page.reload()` e `CT-11` `409 RN-001` preservando inputs), `0` skips.
  - Documentação atualizada em [apps/frontend/README.md](../apps/frontend/README.md).

---

## 2. Onde Paramos e O Que Falta na `US-001`

### Pendente para Concluir a `US-001` (Fechamento de `T5` em Ambiente com Docker + Fases 6 e 7)
1. **Qualidade Final Backend (`T5` — Testcontainers):**
   - Frontend já aprovado em unitários, mutação (`88,10%`) e Playwright E2E (`2/2`), além dos unitários/`@WebMvcTest`/PITest do backend (`decision-core` `97%`, `control-plane` `99%`).
   - Permanece pendente apenas executar `./mvnw.cmd verify` em `Produtos/plataforma-decisao/apps/backend/` em um ambiente com **Docker instalado e ativo** (`docker` ausente nesta máquina) para rodar `EngineControlPlaneIT` contra MongoDB 8 real e encerrar integralmente `T5`/DoD.
2. **Documentação, Execução Local & Sync do Cofre (`T6` — Fases 6 e 7):**
   - Validar execução local ponta a ponta (`rodar-projeto-local` com infra Docker), atualizar `Produtos/plataforma-decisao/README.md`, `CHANGELOG.md`, preencher Camada 4 da `US-001`, mover para `historias/concluidas/` e sincronizar o Cofre (`escrever-documentacao`).

---

## 3. Pontos de Atenção do Ambiente Local

- **JDK 25:** instalado em `C:\Program Files\Java\jdk-25`, porém `JAVA_HOME` global aponta para JDK 21. Sempre exportar `$env:JAVA_HOME = 'C:\Program Files\Java\jdk-25'; $env:Path = "$env:JAVA_HOME\bin;$env:Path"` antes de rodar `./mvnw.cmd`.
- **Node/npm:** atualizado para **Node `v22.23.5`** / `npm 10.9.9` (`C:\Program Files\nodejs\`). No PowerShell, execute `npm.cmd` / `npx.cmd` pois `npm.ps1` é bloqueado pela ExecutionPolicy local.
- **Playwright Chromium:** browser instalado localmente (`playwright install chromium`).
- **Docker:** `docker` não está instalado/disponível nesta máquina (necessário para Testcontainers `EngineControlPlaneIT` via `./mvnw.cmd verify` e `infra/local/docker-compose.yml`).

---

## 4. Próximo Passo Recomendado na Nova Sessão

> **Opção A — Concluir `T5` com Docker + Fases 6 e 7 da `US-001`:**
> *"Leia `Produtos/plataforma-decisao/contexto/estado-sessao.md`, suba o ambiente com Docker, execute `./mvnw.cmd verify` (e `E2E_LIVE_BACKEND=true npm.cmd run test:e2e`), valide `rodar-projeto-local` e finalize Fases 6 e 7 (`escrever-documentacao`) da `US-001`."*
>
> **Opção B — Avançar o backlog para DoR (`Fase 3 BDD` em `US-002`..`US-006`):**
> *"Leia `Produtos/plataforma-decisao/contexto/estado-sessao.md` e use a skill `garantir-qualidade` (Modo 1: BDD) para escrever os casos de teste Gherkin da Camada 3 e aprovar o DoR de `US-002` a `US-006`."*
