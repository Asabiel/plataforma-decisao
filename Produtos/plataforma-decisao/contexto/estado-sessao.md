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
- Cofre de Contexto modular em `vault/`, roteador raiz [AGENTS.md](../../../AGENTS.md), 7 habilidades em `.agents/skills/`, infraestrutura Docker em [docker-compose.yml](../../../infra/local/docker-compose.yml) e isolamento de projetos em [Produtos/README.md](../../../Produtos/README.md).

### Projeto Ativo: `plataforma-decisao` (`Produtos/plataforma-decisao/`)
- **Contexto de Negócio:** [visao-produto.md](./visao-produto.md), [personas.md](./personas.md), [glossario-dominio.md](./glossario-dominio.md), [regras-negocio.md](./regras-negocio.md) (`RN-001` a `RN-010`).
- **Épicos:** [EP-001](./epicos/EP-001-portal-parametrizacao-regras.md) e [EP-002](./epicos/EP-002-runtime-isolado-sincrono-observabilidade.md).
- **ADRs do Projeto:** [ADR-0001](./adrs/ADR-0001-arquitetura-multimodulo-control-execution-plane.md) (Reactor Maven multi-módulo `decision-core`, `control-plane`, `engine-runtime`).
- **Histórias:**
  - `US-001` movida para [historias/em-desenvolvimento/](../historias/em-desenvolvimento/US-001-cadastrar-motor-decisao.md) com `status: em-desenvolvimento`, **Camadas 1, 2 e 3 (BDD `CT-01`..`CT-12` + DoR aprovado)** completas.
  - `US-002` a `US-006` permanecem em `historias/backlog/` (Camada 1 completa).

### Código Backend Já Criado em `Produtos/plataforma-decisao/apps/backend/`
*(Ainda não compilado/testado via Maven — código parcial da `US-001`.)*

- **Reactor & Wrapper:** `pom.xml` pai (`spring-boot-starter-parent:4.2.0`, Java 25, `springdoc:3.2.1`, `pitest-maven:1.30.2`, `pitest-junit5-plugin:1.2.3`), `mvnw`, `mvnw.cmd`, `.mvn/wrapper/maven-wrapper.properties`.
- **Módulo `decision-core` (completo, 100% Java 25 puro):**
  - `decision-core/pom.xml`
  - Produção (`com.plataformadecisao.core.engine`): `EngineKey`, `FieldType`, `InputFieldDefinition`, `OutputFieldDefinition`, `EngineContract`, `ContractFieldValidation`, `InvalidEngineKeyException`, `InvalidEngineContractException`.
  - Testes: `EngineKeyTest`, `EngineContractTest`.
- **Módulo `control-plane` (parcialmente criado):**
  - `control-plane/pom.xml`, `ControlPlaneApplication.java`, `application.yml` (`spring.threads.virtual.enabled=true`, `spring.mvc.problemdetails.enabled=true`), `application-local.yml` (`spring.mongodb.uri` para `plataforma_decisao_db`).
  - `engine/domain/`: exceções (`EngineAlreadyExistsException`, `EngineNotFoundException`, `EngineConcurrencyException`, `InvalidEngineMetadataException`), modelos (`DecisionEngine`, `EnginePage`, `EngineSortField`, `SortDirection`) e portas (`CreateEngineUseCase`, `ListEnginesUseCase`, `GetEngineUseCase`, `UpdateEngineUseCase`, `EngineRepositoryPort`).
  - `engine/application/service/EngineManagementService.java`.
  - `engine/adapter/out/persistence/`: `EngineDocument`, `SpringDataEngineRepository`, `EnginePersistenceMapper`, `MongoEngineRepositoryAdapter`.
  - `engine/config/`: `EngineBeanConfig`, `MongoAuditingConfig`, `LocalCorsConfig`, `OpenApiConfig`.
  - `engine/adapter/in/web/`: `CorrelationIdFilter`, `EngineWebMapper` e todos os 10 DTOs em `dto/` (`CreateEngineRequest`, `UpdateEngineRequest`, `InputFieldRequest`, `OutputFieldRequest`, `InputFieldResponse`, `OutputFieldResponse`, `EngineResponse`, `EngineSummaryResponse`, `PagedResponse`, `FieldViolationResponse`).

---

## 2. Onde Paramos e O Que Falta na `US-001`

### Pendente para Concluir o Backend (`T1`–`T3` + testes backend)
1. Criar `EngineController.java` (`/api/v1/engines`: `POST`, `GET` paginado, `GET /{engineKey}`, `PUT /{engineKey}`) e `GlobalExceptionHandler.java` (`ProblemDetail` RFC 9457) em `control-plane/src/main/java/com/plataformadecisao/controlplane/engine/adapter/in/web/`.
2. Criar testes do `control-plane`:
   - Unitários: `DecisionEngineTest`, `ListEnginesQueryTest`, `EngineManagementServiceTest`, `MongoEngineRepositoryAdapterTest`.
   - Web MVC: `EngineControllerTest` (no Spring Boot 4.2.0 usar `@WebMvcTest` de `org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest` e `@MockitoBean` de `org.springframework.test.context.bean.override.mockito.MockitoBean`).
   - Integração: `EngineControlPlaneIT` (no Testcontainers 2.0.5 usar `org.testcontainers.mongodb.MongoDBContainer` com `mongo:8` e `@ServiceConnection`).
3. Executar no backend com `JAVA_HOME` apontando para JDK 25:
   - `./mvnw.cmd test`
   - `./mvnw.cmd test-compile org.pitest:pitest-maven:mutationCoverage` (meta `>= 80%`)
   - `./mvnw.cmd package -DskipTests`
   - Auditoria de pureza hexagonal (`0` imports Spring/Mongo/Jackson em `decision-core` e `control-plane/.../engine/{domain,application}`).
4. Atualizar [apps/backend/README.md](../apps/backend/README.md) e marcar `T1`, `T2` e `T3` como `[x]` na `US-001`.

### Pendente Depois do Backend
- **Frontend Angular 22+ (`T4`):** scaffold e `features/engines/` em `Produtos/plataforma-decisao/apps/frontend/` (`desenvolver-frontend-angular`).
- **Qualidade Final & Docs (`T5`–`T6`):** Vitest + StrykerJS, E2E Playwright, validação Docker/Testcontainers (quando Docker estiver disponível) e sincronização do Cofre (`escrever-documentacao`).

---

## 3. Pontos de Atenção do Ambiente Local

- **JDK 25:** instalado em `C:\Program Files\Java\jdk-25`, porém `JAVA_HOME` global aponta para JDK 21 (`C:\Program Files\Eclipse Adoptium\jdk-21.0.7.6-hotspot\`). Sempre exportar `$env:JAVA_HOME = 'C:\Program Files\Java\jdk-25'; $env:Path = "$env:JAVA_HOME\bin;$env:Path"` antes de rodar `./mvnw.cmd`.
- **Docker / Angular CLI:** `docker` e `ng` não foram encontrados no `PATH` no último diagnóstico (`check-prereqs.ps1`).

---

## 4. Próximo Passo Recomendado na Nova Sessão

> **Prompt sugerido para retomar em uma nova conversa limpa:**
> *"Leia `Produtos/plataforma-decisao/contexto/estado-sessao.md` e use a skill `desenvolver-backend-java` para concluir o backend (`EngineController`, `GlobalExceptionHandler`, suíte de testes unitários/PITest e `*IT`) da `US-001` do projeto `plataforma-decisao`."*
