---
id: US-009
epico: EP-003
titulo: "Criar área exclusiva DMN (Apache KIE) no Portal e gerenciar cadastro segregado de motores"
status: concluida
prioridade: alta
regras_negocio: [RN-001, RN-013]
adrs: [ADR-0001, ADR-0002, ADR-0003]
atualizado_em: 2026-11-21
tags: [historia, apache-kie, dmn, control-plane, portal, ep-003]
---

# US-009 — Criar área exclusiva DMN (Apache KIE) no Portal e gerenciar cadastro segregado de motores

> **História Evolutiva em 4 Camadas:** Consulte [quality-gates.md](../../../../vault/04-qualidade/quality-gates.md) para validar DoR e DoD.

---

## Camada 1 — Visão de Negócio (`criar-historia-negocio`)

### 1.1 Contexto e Valor de Negócio
Para incorporar motores baseados no padrão aberto **DMN** via **Apache KIE** sem interferir nos motores de Tabela de Decisão nativos já em operação (`EP-001` e `EP-002`), o Portal precisa oferecer uma **área exclusiva de governança e gestão para motores `APACHE_KIE_DMN`** e validar, desde o início, a compatibilidade do motor KIE embarcado com a stack da plataforma (Java 25 LTS / Spring Boot 4.2).

Sem essa segregação explícita, cadastros, telas de parametrização e futuras instâncias de runtime ficariam misturados, gerando confusão para os usuários de negócio (`PER-01`) e risco operacional para Engenharia de Plataforma (`PER-02`).

### 1.2 Narrativa da História
- **Como** Engenheiro de Plataforma / SRE (`PER-02`) e Analista de Regras de Negócio (`PER-01`)
- **Quero** acessar uma área exclusiva no Portal para cadastrar, listar, consultar e atualizar metadados de motores do tipo Apache KIE/DMN
- **Para que** eu possa governar decisões padrão DMN em um espaço totalmente isolado dos motores nativos existentes, garantindo integridade e compatibilidade técnica desde a primeira entrega.

### 1.3 Regras de Negócio Vinculadas
*(Todas registradas em [regras-negocio.md](../../contexto/regras-negocio.md))*
- `RN-001`: Identificador único `engineKey` em formato `kebab-case` (`3..64` caracteres).
- `RN-013`: Classificação explícita como `APACHE_KIE_DMN` e segregação total do fluxo administrativo em área exclusiva no Portal, impedindo mistura operacional com motores `NATIVE`.

### 1.4 Critérios de Aceite de Negócio
- `CA-01` **Área exclusiva no Portal:** O Portal passa a exibir navegação dedicada para a área **Motores DMN (KIE)** totalmente separada da lista e rotas dos motores nativos existentes.
- `CA-02` **Cadastro e unicidade:** É possível cadastrar um novo motor DMN informando `engineKey` (`kebab-case`), nome, descrição e identificação do namespace/modelo padrão DMN; tentativas com `engineKey` duplicado ou formato inválido retornam erro estruturado mantendo o formulário intacto.
- `CA-03` **Consulta, paginação e edição controlada:** A área exclusiva lista apenas motores `APACHE_KIE_DMN` com busca/paginação, exibe detalhes completos do motor e permite editar nome/descrição e namespace/nome do modelo mantendo `engineKey` imutável e proteção contra edição concorrente.
- `CA-04` **Mitigação de compatibilidade validada (ADR):** A escolha arquitetural de embutir o motor DMN KIE sem starters incompatíveis com a geração atual da plataforma (Spring Boot 4 / Java 25) é formalizada em ADR e comprovada por inicialização e testes funcionais na camada backend.
- `CA-05` **Zero regressão no fluxo nativo:** Todos os fluxos existentes dos motores nativos continuam operando sem alteração de contrato, layout ou comportamento.

### 1.5 Escopo, Fora de Escopo e Dependências
- **Inclui:**
  - Registro formal da decisão arquitetural da linha Apache KIE/DMN ([ADR-0003](../../contexto/adrs/ADR-0003-motor-apache-kie-dmn.md)).
  - Cadastro, listagem paginada, detalhe e atualização de metadados de motores `APACHE_KIE_DMN` segregados do catálogo nativo.
  - Probe de compatibilidade `kie-dmn-core:10.2.0` + `HealthIndicator` Actuator (`kieDmn`).
  - Navegação e telas exclusivas da área DMN no Portal.
- **Não inclui (fora de escopo desta fatia):**
  - Editor visual DMN e upload/edição de XML `.dmn` (`US-010`).
  - Sandbox DMN (`US-011`), publicação (`US-012`), microsserviço `kie-engine-runtime` (`US-013`) e topologia (`US-014`).
- **Diretriz de Mitigação:** utilizar dependência pura do avaliador KIE DMN (`org.kie:kie-dmn-core:10.2.0`, sem starters acoplados a versões anteriores de Spring Boot/Jackson) e garantir segregação explícita de persistência/rotas por `engineType`.
- **Dependências:** Base entregue do Control Plane e Portal (`US-001` a `US-008`).

---

## Camada 2 — Refinamento Técnico / Engenharia de Software (`refinar-historia-tecnica`)

### 2.1 Análise de Impacto Arquitetural
- **Bounded Context Dedicado (`control-plane`):** `com.plataformadecisao.controlplane.kiedmn` estruturado em Arquitetura Hexagonal estrita:
  - `domain/` (`model`, `exception`, `port.in`, `port.out`) e `application/` (`KieEngineManagementService`): Java 25 puro, **zero** imports de Spring, MongoDB, Jackson ou `org.kie.*`/`org.drools.*`. Reutiliza apenas `com.plataformadecisao.core.engine.EngineKey` de `decision-core` (`RN-001`).
  - `adapter/out/kie/`: `KieDmnRuntimeProbeAdapter` (embarcando `org.kie:kie-dmn-core:10.2.0` sem Kogito Spring Boot starters, conforme `ADR-0003`) e `KieDmnHealthIndicator` (`org.springframework.boot.health.contributor.HealthIndicator`, Spring Boot 4.2.0).
  - `adapter/out/persistence/`: `KieEngineDocument`, `SpringDataKieEngineRepository`, `KieEnginePersistenceMapper`, `MongoKieEngineRepositoryAdapter`.
  - `adapter/in/web/`: `KieEngineController` (`/api/v1/kie-engines`), DTOs, `KieEngineWebMapper`, e tratamento de exceções KIE no `GlobalExceptionHandler` com `ProblemDetail` RFC 9457.
  - `config/`: `KieEngineBeanConfig`.
- **Reuso Compartilhado Sem Mistura:** Reutiliza `EngineKey` (`decision-core`), `PagedResponse<T>`, `FieldViolationResponse` e `GlobalExceptionHandler` (`RFC 9457`). Não altera `engines`, `rule_drafts` ou `rule_snapshots`.

### 2.2 Contratos REST (OpenAPI)
Base path exclusivo: `/api/v1/kie-engines` (tag OpenAPI `KIE DMN Engines`).

1. **`POST /api/v1/kie-engines`** — `201 Created` (`Location: /api/v1/kie-engines/{engineKey}`)
   - Request JSON:
     ```json
     {
       "engineKey": "credito-dmn",
       "name": "Avaliação de Crédito DMN",
       "description": "Motor de crédito baseado em DRD e Decision Table DMN.",
       "modelNamespace": "https://plataforma-decisao.local/dmn/credito-dmn",
       "modelName": "CreditoPF"
     }
     ```
   - Response JSON (`KieEngineResponse`): `{ "id", "engineKey", "engineType": "APACHE_KIE_DMN", "name", "description", "modelNamespace", "modelName", "latestPublishedVersion": null, "version": 0, "createdAt", "updatedAt" }`.
2. **`GET /api/v1/kie-engines?page=0&size=20&sort=createdAt,desc&search=`** — `200 OK` (`PagedResponse<KieEngineSummaryResponse>`)
   - `sort` suporta `createdAt`, `name`, `engineKey` com direção `asc|desc`.
   - `search` filtra por substring *case-insensitive* em `engineKey`, `name`, `description` ou `modelName`.
3. **`GET /api/v1/kie-engines/{engineKey}`** — `200 OK` (`KieEngineResponse`) ou `404 KIE_ENGINE_NOT_FOUND`.
4. **`PUT /api/v1/kie-engines/{engineKey}`** — `200 OK` (`KieEngineResponse`)
   - Request JSON (`UpdateKieEngineRequest`): `{ "name", "description", "modelNamespace", "modelName", "version": 0 }`.
   - `engineKey` é imutável no path/agregado (`engineType` permanece fixo em `APACHE_KIE_DMN`).
   - Códigos de erro `ProblemDetail` (`application/problem+json`):
     - `400 VALIDATION_ERROR` / `INVALID_KIE_ENGINE_METADATA` (`name` fora de `3..100`, `description > 500`, `modelNamespace` vazio/URI inválida ou `> 255`, `modelName` fora de `1..120`, `version < 0` ou `sort` inválido)
     - `404 KIE_ENGINE_NOT_FOUND`
     - `409 KIE_ENGINE_ALREADY_EXISTS` (`engineKey` duplicado na coleção `kie_engines`)
     - `409 KIE_ENGINE_CONCURRENCY_CONFLICT` (*optimistic lock* via `@Version`)
     - `422 INVALID_ENGINE_KEY` (`engineKey` fora do padrão `kebab-case` `3..64`)

### 2.3 Mensageria Kafka (KRaft)
- Não aplicável diretamente na `US-009` (publicação `.dmn` e eventos Kafka entram na `US-012`; heartbeat `APACHE_KIE_DMN` na `US-014`). Contudo, nenhum tópico existente de motores nativos é alterado.

### 2.4 Modelagem MongoDB
- **Coleção dedicada:** `kie_engines` (segregada de `engines` conforme `RN-013`).
- **Documento (`KieEngineDocument`):**
  - `id` (`@Id String`)
  - `engineKey` (`String`, obrigatório, único)
  - `engineType` (`String`, constante `"APACHE_KIE_DMN"`)
  - `name` (`String`), `description` (`String`, opcional)
  - `modelNamespace` (`String`, URI de namespace DMN `<= 255` caracteres)
  - `modelName` (`String`, nome do modelo DMN `1..120` caracteres)
  - `latestPublishedVersion` (`Integer`, `null` na `US-009`)
  - `version` (`@Version Long`)
  - `createdAt` (`Instant`), `updatedAt` (`Instant`)
- **Índices obrigatórios (`auto-index-creation: true`):**
  - `idx_kie_engines_engine_key_unique`: `{ engineKey: 1 }`, `unique = true`
  - `idx_kie_engines_created_at_desc`: `{ createdAt: -1 }`
  - `idx_kie_engines_name`: `{ name: 1 }`

### 2.5 Impacto Frontend Angular 22+
- **Rotas e Navegação (`app.routes.ts` + `layout-shell.component.html`):**
  - Rota lazy-loaded dedicada `/kie-engines` (`KIE_ENGINES_ROUTES`, título `'Motores DMN (KIE) — Plataforma de Decisão'`).
  - Item de menu exclusivo **`Motores DMN (KIE)`** em `<nav class="main-nav">`, separado de **`Motores`** (`/engines`) e **`Topologia`** (`/topology`).
- **Feature isolada (`src/app/features/kie-engines/`):**
  - `models/kie-engine.model.ts`: contratos TypeScript fortemente tipados (`engineType: 'APACHE_KIE_DMN'`).
  - `data/kie-engines-api.service.ts` e `data/kie-engines.store.ts` (Signals + `inject`, estado reativo sem Zone.js).
  - `ui/kie-engine-table/kie-engine-table.component.*`: tabela acessível com badge `APACHE_KIE_DMN`, `modelName`, `versão` e ações.
  - `pages/kie-engine-list/`, `pages/kie-engine-form/`, `pages/kie-engine-detail/`: Standalone Components, `ChangeDetectionStrategy.OnPush`, `@if`/`@for`, `ReactiveFormsModule` tipado, preservação integral do formulário em erros `400`/`409`/`422`, e indicação clara de roadmap das próximas fatias (`US-010`, `US-011`, `US-012`) no detalhe.

### 2.6 Requisitos Não Funcionais (Segurança, Performance, Observabilidade)
- **Compatibilidade / Saúde:** Actuator `/actuator/health` expõe indicador `kieDmn` com `kieVersion: 10.2.0` e `engineType: APACHE_KIE_DMN` executando validação em memória do motor DMN sem exigir starters Kogito.
- **Segurança:** Validação estrita de `modelNamespace` (URI sintaticamente válida sem espaços nem esquema inseguro — apenas `http://`, `https://` ou `urn:` aceitos), sanitização de `search` contra metacaracteres Regex em consultas MongoDB quando aplicável (uso de métodos derivados Spring Data ou escape seguro).
- **Performance:** Consulta paginada indexada por `createdAt`, `name` ou `engineKey`; paginação limitada a `1 <= size <= 100`.
- **Observabilidade:** Logs estruturados nos casos de uso de criação/atualização com `engineKey` e propagação de `correlationId` via MDC/ProblemDetail.

### 2.7 Decomposição em Tarefas Técnicas
1. **Spike Fase 0 + ADR-0003:** Adicionar `org.kie:kie-dmn-core:10.2.0`, comprovar compilação/avaliação DMN em Java 25 + Jackson 3 + Spring Boot 4.2.0 e redigir [ADR-0003](../../contexto/adrs/ADR-0003-motor-apache-kie-dmn.md). *(Concluído na Fase 0/1)*
2. **Domínio & Aplicação `kiedmn`:** Implementar `KieEngine`, `EngineType`, paginação/ordenação, exceções, portas `in`/`out` e `KieEngineManagementService`.
3. **Adaptadores Backend `control-plane`:** Implementar persistência MongoDB (`kie_engines`), `KieDmnRuntimeProbeAdapter` + `KieDmnHealthIndicator`, `KieEngineController` (`/api/v1/kie-engines`), `GlobalExceptionHandler` e `KieEngineBeanConfig`.
4. **Qualidade Backend:** Escrever testes unitários, `@WebMvcTest`, `KieEngineControlPlaneIT` (Testcontainers MongoDB 8) incluindo prova de segregação `engines` vs `kie_engines` e health `kieDmn`; atualizar PITest em `control-plane/pom.xml` e validar `>= 80%`.
5. **Frontend Angular 22.3 (`features/kie-engines/`):** Atualizar navegação e rotas, criar store/API/tabela/páginas Standalone + `OnPush` + Vitest + Stryker (`>= 75%`) + Playwright E2E.
6. **Documentação & DoD:** Atualizar `regras-negocio.md` (`RN-013` -> `ativa`), `contratos-rest-control-plane.md`, `EP-003`, READMEs, `CHANGELOG.md`, `estado-sessao.md` e mover para `historias/concluidas/`.

---

## Camada 3 — Qualidade e Casos de Teste BDD (`garantir-qualidade`)

### 3.1 Cenários BDD (Gherkin)

```gherkin
Funcionalidade: Área exclusiva e cadastro segregado de motores DMN (Apache KIE)

  Cenário: CT-01 — Compatibilidade do motor Apache KIE DMN em Java 25 e Spring Boot 4.2
    Dado que a dependência org.kie:kie-dmn-core está configurada sem starters Kogito Spring Boot 3.x
    Quando o adaptador de compatibilidade compila um modelo DMN 1.5 com tabela FEEL e avalia entradas
    Então as decisões retornam os resultados esperados sem erro de classpath ou conflito com Jackson 3
    E o indicador Actuator kieDmn reporta status UP com a versão do KIE

  Cenário: CT-02 — Cadastrar novo motor Apache KIE DMN com sucesso
    Dado que estou na área exclusiva "Motores DMN (KIE)" em /kie-engines/new
    Quando preencho engineKey "credito-dmn", nome "Avaliação de Crédito DMN", namespace "https://plataforma-decisao.local/dmn/credito-dmn" e modelo "CreditoPF"
    E envio POST /api/v1/kie-engines
    Então a API responde 201 Created com Location "/api/v1/kie-engines/credito-dmn" e engineType "APACHE_KIE_DMN"
    E o motor é salvo exclusivamente na coleção kie_engines com version 0

  Cenário: CT-03 — Rejeitar engineKey duplicado ou inválido preservando formulário
    Dado que já existe um motor DMN cadastrado com engineKey "credito-dmn"
    Quando tento cadastrar outro motor DMN com engineKey "credito-dmn"
    Então a API responde 409 Conflict com código KIE_ENGINE_ALREADY_EXISTS em ProblemDetail
    E quando informo engineKey "Credito_DMN" fora do padrão kebab-case a API responde 422 INVALID_ENGINE_KEY
    E no Portal os valores preenchidos no formulário permanecem intactos junto ao alerta de erro

  Cenário: CT-04 — Segregação total entre catálogos de motores nativos e DMN (KIE)
    Dado que existe um motor nativo "elegibilidade-credito" na coleção engines e um motor DMN "credito-dmn" na coleção kie_engines
    Quando listo GET /api/v1/kie-engines ou acesso /kie-engines no Portal
    Então apenas o motor "credito-dmn" (APACHE_KIE_DMN) é retornado
    E quando listo GET /api/v1/engines ou acesso /engines no Portal
    Então apenas o motor "elegibilidade-credito" é retornado sem qualquer alteração de contrato ou layout

  Cenário: CT-05 — Listagem paginada, busca por termo e consulta de detalhes
    Dado que existem múltiplos motores DMN cadastrados
    Quando consulto GET /api/v1/kie-engines com search="credito", page=0 e size=10
    Então recebo apenas os motores DMN correspondentes ordenados conforme solicitado
    E ao consultar GET /api/v1/kie-engines/credito-dmn visualizo namespace, modelName, version e timestamps completos

  Cenário: CT-06 — Atualização controlada com engineKey imutável e controle otimista
    Dado que o motor DMN "credito-dmn" está na versão 0
    Quando atualizo nome, descrição, modelNamespace e modelName enviando version 0
    Então a API responde 200 OK com version 1 preservando engineKey e engineType "APACHE_KIE_DMN"
    E quando envio nova atualização com version desatualizada 0 recebo 409 KIE_ENGINE_CONCURRENCY_CONFLICT

  Cenário: CT-07 — Validação estrita de metadados DMN (namespace e modelName)
    Dado uma requisição de criação ou edição de motor DMN
    Quando informo name menor que 3 caracteres, modelNamespace vazio/URI inválida ou modelName vazio
    Então a API rejeita com 400 VALIDATION_ERROR ou INVALID_KIE_ENGINE_METADATA listando o campo violado

  Cenário: CT-08 — Navegação dedicada e estados reativos na UI Angular Zoneless
    Dado que acesso o Portal Web
    Quando verifico a barra de navegação principal
    Então visualizo o link dedicado "Motores DMN (KIE)" apontando para /kie-engines ao lado de "Motores" e "Topologia"
    E ao criar, filtrar, detalhar e editar um motor DMN pela interface o fluxo completa sem erros de console
```

### 3.2 Matriz de Rastreabilidade
| Critério de Aceite | Regra de Negócio | Casos de Teste (`CT`) |
| :---: | :---: | :---: |
| `CA-01` Área exclusiva no Portal | `RN-013` | `CT-04`, `CT-08` |
| `CA-02` Cadastro e unicidade | `RN-001`, `RN-013` | `CT-02`, `CT-03`, `CT-07` |
| `CA-03` Consulta, paginação e edição controlada | `RN-001`, `RN-013` | `CT-05`, `CT-06` |
| `CA-04` Mitigação de compatibilidade validada (`ADR-0003`) | `RN-013` | `CT-01` |
| `CA-05` Zero regressão no fluxo nativo | `RN-001`, `RN-013` | `CT-04`, `CT-08` |

### 3.3 Alvos de Qualidade e Mutação
- **Backend Java 25 (`control-plane`):** cobertura de linha e **mutation score >= 80%** no PITest incluindo `com.plataformadecisao.controlplane.kiedmn.domain.*` e `com.plataformadecisao.controlplane.kiedmn.application.*`, além de pureza hexagonal (`0` imports proibidos em `domain`/`application`).
- **Frontend Angular 22.3 (`features/kie-engines/`):** **mutation score >= 75%** no StrykerJS, `ChangeDetectionStrategy.OnPush` em 100% dos componentes, `0` diretivas legadas, e aprovação completa no Playwright E2E sem regressão nos `10` specs existentes.

---

## Camada 4 — Registro de Entrega e Sincronização (`escrever-documentacao`)

### 4.1 Checklist Definition of Done (DoD)
- [x] `ADR-0003` documentada e aprovada
- [x] Backend e área exclusiva DMN implementados segundo padrões do Cofre sem regressão no fluxo nativo
- [x] Testes unitários verdes, mutação (PITest/Stryker) nos alvos e testes de integração/E2E verdes
- [x] Documentação do projeto (`README.md`, `CHANGELOG.md`, `estado-sessao.md`, contratos REST) sincronizada

### 4.2 Evidências e Documentos Atualizados
- **Comandos executados / Scores:**
  - Spike de compatibilidade Apache KIE (`.\mvnw.cmd -pl control-plane test "-Dtest=KieDmnCompatibilityTest"`): `2/2` aprovados em Java 25 LTS + Spring Boot 4.2.0 (`org.kie:kie-dmn-core:10.2.0` + `Jackson 3`).
  - Unitários & `@WebMvcTest` Control Plane (`.\mvnw.cmd -pl control-plane test`): `163/163` aprovados (`0` falhas, `0` skips).
  - Pureza hexagonal (`kiedmn/{domain,application}`): `0` imports proibidos (`org.springframework`, `org.kie`, `org.drools`, `jackson`, `org.bson`, `jakarta.validation`).
  - Full Reactor (`.\mvnw.cmd verify`): **`266/266` aprovados** (`47` `decision-core`, `163` unitários/`@WebMvcTest` + `15` Testcontainers ITs `control-plane` incluindo `KieEngineControlPlaneIT`, `40` unitários/`@WebMvcTest` + `1` `EngineRuntimeIT` `engine-runtime`), `0` falhas, `0` skips.
  - PITest Control Plane (`.\mvnw.cmd -pl control-plane test-compile org.pitest:pitest-maven:mutationCoverage`): **`86%`** (`344/399` mutantes mortos, cobertura de linha `885/894 = 99%`, `5` sem cobertura; recorte `kiedmn`: **`77/88 = 87.5%`**).
  - Testes unitários Frontend (`npm.cmd test`): **`43` arquivos / `103/103` testes Vitest passando** (`0` falhas, `0` skips).
  - Build de Produção (`npm.cmd run build`): concluído com sucesso (`10.325s`), chunk inicial `290.81 kB` (`79.73 kB` gzip) + lazy chunks para `kie-engine-{list,form,detail}-page`.
  - Auditoria Angular 22+: `4/4` componentes em `features/kie-engines/` com `ChangeDetectionStrategy.OnPush`, `0` diretivas legadas em arquivos de produção.
  - StrykerJS focado em `features/kie-engines/`: **`80,51%`** *mutation score* (`217` mortos, `2` timeout, `53` sobreviventes, **`0` sem cobertura**; threshold `75%`).
  - Playwright E2E (`npx.cmd playwright test`): **`11/11` fluxos aprovados** em Chromium (`31.5s`, incluindo `e2e/kie-engines.spec.ts` e zero regressão nos `10` specs existentes).
- **Arquivos atualizados no Projeto / Cofre:**
  - [ADR-0003-motor-apache-kie-dmn.md](../../contexto/adrs/ADR-0003-motor-apache-kie-dmn.md)
  - [regras-negocio.md](../../contexto/regras-negocio.md) (`RN-013` -> `ativa`)
  - [EP-003-motor-decisao-apache-kie-dmn.md](../../contexto/epicos/EP-003-motor-decisao-apache-kie-dmn.md)
  - [contratos-rest-control-plane.md](../../docs/contratos-rest-control-plane.md)
  - [README.md](../../README.md), [apps/backend/README.md](../../apps/backend/README.md), [apps/frontend/README.md](../../apps/frontend/README.md)
  - [CHANGELOG.md](../../CHANGELOG.md), [estado-sessao.md](../../contexto/estado-sessao.md)
