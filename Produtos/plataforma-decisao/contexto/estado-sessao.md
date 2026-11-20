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
  - `US-001` em [historias/em-desenvolvimento/](../historias/em-desenvolvimento/US-001-cadastrar-motor-decisao.md) (`status: em-desenvolvimento`, Camadas 1, 2 e 3 + `CT-13` `RN-011` + DoR completo, e tarefas backend `T1`, `T2` e `T3` concluídas).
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

---

## 2. Onde Paramos e O Que Falta na `US-001`

### Pendente para Concluir a `US-001`
1. **Frontend Angular 22+ (`T4`):** scaffold e implementação de `core/`, `shared/ui/ProblemDetailAlertComponent` e `features/engines/` em `Produtos/plataforma-decisao/apps/frontend/` usando a skill `desenvolver-frontend-angular`.
2. **Qualidade Final (`T5`):**
   - Testes unitários Vitest + mutação StrykerJS (`>= 75%`) e E2E Playwright no frontend.
   - Executar `./mvnw.cmd verify` no backend quando Docker estiver disponível para validar `EngineControlPlaneIT` com MongoDB 8 real.
3. **Documentação & Sync do Cofre (`T6`):** atualizar `Produtos/plataforma-decisao/README.md`, `CHANGELOG.md`, preencher Camada 4 da `US-001`, mover para `historias/concluidas/` e sincronizar o Cofre (`escrever-documentacao`).

---

## 3. Pontos de Atenção do Ambiente Local

- **JDK 25:** instalado em `C:\Program Files\Java\jdk-25`, porém `JAVA_HOME` global aponta para JDK 21. Sempre exportar `$env:JAVA_HOME = 'C:\Program Files\Java\jdk-25'; $env:Path = "$env:JAVA_HOME\bin;$env:Path"` antes de rodar `./mvnw.cmd`.
- **Node/npm:** `node.exe` e `npm.ps1` disponíveis no `PATH` (`C:\Program Files\nodejs\`).
- **Docker / Angular CLI:** `docker` e `ng` global não foram encontrados no `PATH` no diagnóstico local (para Angular CLI pode-se usar `npx @angular/cli` ou instalação local; para Testcontainers/infra local é necessário Docker).

---

## 4. Próximo Passo Recomendado na Nova Sessão

> **Opção A — Continuar implementação da `US-001` (Frontend Angular 22+ `T4`):**
> *"Leia `Produtos/plataforma-decisao/contexto/estado-sessao.md` e use a skill `desenvolver-frontend-angular` para realizar o scaffold Angular 22+ e implementar a feature `engines` (`T4`) da `US-001` do projeto `plataforma-decisao`."*
>
> **Opção B — Avançar o backlog para DoR (`Fase 3 BDD` em `US-002`..`US-006`):**
> *"Leia `Produtos/plataforma-decisao/contexto/estado-sessao.md` e use a skill `garantir-qualidade` (Modo 1: BDD) para escrever os casos de teste Gherkin da Camada 3 e aprovar o DoR de `US-002` a `US-006`."*
