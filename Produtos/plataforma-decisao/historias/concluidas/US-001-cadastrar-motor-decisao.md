---
id: US-001
epico: EP-001
titulo: "Cadastrar motor de decisão e definir contrato de entrada e saída"
status: concluida
prioridade: alta
regras_negocio: [RN-001, RN-002, RN-011]
adrs: [ADR-0001]
atualizado_em: 2026-11-20
tags: [historia, control-plane, motor]
---

# US-001 — Cadastrar motor de decisão e definir contrato de entrada e saída

> **História Evolutiva em 4 Camadas:** Consulte [quality-gates.md](../../../../vault/04-qualidade/quality-gates.md) para validar DoR e DoD.

---

## Camada 1 — Visão de Negócio (`criar-historia-negocio`)

### 1.1 Contexto e Valor de Negócio
Para que o Portal Único consiga governar múltiplos domínios isolados (como `elegibilidade-credito` e `alerta-fraude`), o primeiro passo é permitir o cadastro de cada motor com um identificador único (`engineKey`) e o contrato explícito dos campos que ele aceita na entrada e retorna na saída.

### 1.2 Narrativa da História
- **Como** Engenheiro de Plataforma (`PER-02`) ou Analista de Regras (`PER-01`) (em [personas.md](../../contexto/personas.md))
- **Quero** cadastrar um novo motor de decisão no Portal informando seu `engineKey`, nome, descrição e os campos tipados de entrada e saída
- **Para que** as regras desse domínio possam ser parametrizadas com segurança e cada container de execução saiba exatamente qual motor representa.

### 1.3 Regras de Negócio Vinculadas
*(Registradas em [regras-negocio.md](../../contexto/regras-negocio.md))*
- `RN-001`: Todo motor deve possuir um `engineKey` único em formato `kebab-case` (letras minúsculas, números e hífen).
- `RN-002`: Um motor deve declarar ao menos 1 campo de entrada e 1 campo de saída no seu contrato antes de publicar regras.
- `RN-011`: Alterações no contrato que removam ou mudem o tipo de campo referenciado pelo rascunho (`DRAFT`) ativo são bloqueadas com conflito (`409` / `RN-011`); versões publicadas permanecem isoladas via `contractSnapshot`.

### 1.4 Critérios de Aceite de Negócio
- `CA-01`: O usuário consegue criar um motor informando `engineKey`, `nome`, `descrição`, campos de entrada (`nome`, `tipo`: `STRING | NUMBER | BOOLEAN | LIST`, `obrigatório`) e campos de saída (`nome`, `tipo`).
- `CA-02`: O sistema bloqueia o cadastro se o `engineKey` já existir ou não estiver no formato `kebab-case` (`RN-001`), exibindo mensagem clara ao usuário.
- `CA-03`: O Portal exibe a listagem dos motores cadastrados com `engineKey`, nome, quantidade de campos do contrato e status da última versão publicada (ou "Sem versão publicada").
- `CA-04`: É possível visualizar e editar metadados/contrato de um motor já cadastrado; alterações incompatíveis que removam ou alterem o tipo de campos usados por um rascunho ativo são bloqueadas (`409` / `RN-011`).

### 1.5 Escopo, Fora de Escopo e Dependências
- **Inclui:** Criação, listagem e visualização/edição básica de motores e seus contratos de entrada/saída no Portal (API + UI Angular + persistência MongoDB).
- **Não inclui (fora de escopo desta fatia):** Edição da tabela de decisão (`US-002`), simulação (`US-003`), publicação (`US-004`), execução em containers (`US-005`), arquivamento/exclusão de motores e autenticação/RBAC (fora do escopo do MVP conforme [visao-produto.md](../../contexto/visao-produto.md)).
- **Dependências:** Nenhuma (primeira história fundacional do produto).

---

## Camada 2 — Refinamento Técnico / Engenharia de Software (`refinar-historia-tecnica`)

### 2.1 Análise de Impacto Arquitetural
- **Decisões Arquiteturais / ADRs:** [ADR-0001](../../contexto/adrs/ADR-0001-arquitetura-multimodulo-control-execution-plane.md) — define o **Reactor Maven Multi-Módulo** em `Produtos/plataforma-decisao/apps/backend/`.
- **Backend (`Produtos/plataforma-decisao/apps/backend/`):**
  - **Parent `pom.xml`:** Java 25 LTS (`--release 25`), Spring Boot `4.2.0`, Jackson 3 (`tools.jackson.*`), JUnit 6 + Maven Surefire/Failsafe `3.5.x+`, PITest `1.30.2` (`pitest-junit5-plugin`).
  - **Módulo `decision-core` (Java 25 puro — zero dependências Spring/Mongo/Kafka):**
    - Pacote `com.plataformadecisao.core.engine`:
      - `EngineKey` (`record`): valida e normaliza (`trim`) formato `kebab-case` `^[a-z0-9]+(?:-[a-z0-9]+)*$`, comprimento `3..64` (`RN-001`).
      - `FieldType` (`enum`): `STRING`, `NUMBER`, `BOOLEAN`, `LIST`.
      - `InputFieldDefinition` (`record`): `name`, `type`, `required`, `description`.
      - `OutputFieldDefinition` (`record`): `name`, `type`, `description`.
      - `EngineContract` (`record`): garante `>= 1` campo de entrada e `>= 1` campo de saída (`RN-002`), máximo de `50` campos por lista, nomes no padrão `^[a-zA-Z][a-zA-Z0-9_]{0,63}$` e unicidade *case-insensitive* dentro de `inputFields` e dentro de `outputFields`.
      - Exceções de domínio puras: `InvalidEngineKeyException`, `InvalidEngineContractException`.
  - **Módulo `control-plane` (Spring Boot 4.2.0 `:8080`, Arquitetura Hexagonal no contexto `engine`):**
    - `domain/model`: `DecisionEngine` (`id`, `engineKey` imutável, `name`, `description`, `contract`, `latestPublishedVersion` nullable, `version`, `createdAt`, `updatedAt`, `update(...)`, `hasValidContractForPublication()`), `EnginePage` (`items`, `page`, `size`, `totalElements`, `totalPages`).
    - `domain/exception`: `EngineAlreadyExistsException`, `EngineNotFoundException`, `EngineConcurrencyException`, `InvalidEngineMetadataException`, `IncompatibleContractChangeException` (`RN-011`).
    - `domain/port/in`: `CreateEngineUseCase`, `ListEnginesUseCase`, `GetEngineUseCase`, `UpdateEngineUseCase`.
    - `domain/port/out`: `EngineRepositoryPort`, `EngineContractCompatibilityPort` (valida `RN-011` na atualização de contrato; implementação padrão *no-op* via `@ConditionalOnMissingBean` em `EngineBeanConfig`, substituída pelo adaptador real de rascunho na `US-002`).
    - `application/service`: `EngineManagementService`.
    - `adapter/in/web`: `EngineController`, DTOs `record`, `EngineWebMapper`, `GlobalExceptionHandler` (`ProblemDetail` RFC 9457), `CorrelationIdFilter`.
    - `adapter/out/persistence`: `EngineDocument`, `SpringDataEngineRepository`, `EnginePersistenceMapper`, `MongoEngineRepositoryAdapter`.
    - `config`: `EngineBeanConfig`, `MongoAuditingConfig`, `LocalCorsConfig` (`@Profile("local")`), `OpenApiConfig`.
- **Frontend (`Produtos/plataforma-decisao/apps/frontend/`):**
  - Scaffold Angular 22+ (Standalone Components, Zoneless, `ChangeDetectionStrategy.OnPush`, `@angular/build`, TypeScript `strict: true`, Vitest + StrykerJS, `proxy.conf.json` redirecionando `/api` para `http://localhost:8080`).
  - `core/`: `LayoutShellComponent`, `correlation-id.interceptor.ts`, `problem-detail.model.ts`, `problem-detail.interceptor.ts`.
  - `shared/ui/`: `ProblemDetailAlertComponent`.
  - `features/engines/`: `models/`, `data/`, `ui/`, `pages/`, `engines.routes.ts`.

---

### 2.2 Contratos REST (OpenAPI)
**Headers padrão:** `Content-Type: application/json` e propagação de `X-Correlation-Id` (gerado automaticamente quando ausente e devolvido na resposta).

| Método e Rota | Request DTO | Response (`2xx`) | Erros (`ProblemDetail`) | Idempotência |
| :--- | :--- | :--- | :--- | :--- |
| `POST /api/v1/engines` | `CreateEngineRequest` | `201 Created` (`EngineResponse` + header `Location: /api/v1/engines/{engineKey}`) | `400`, `409`, `422` | Não (`engineKey` único) |
| `GET /api/v1/engines?page=0&size=20&sort=createdAt,desc&search=` | `—` | `200 OK` (`PagedResponse<EngineSummaryResponse>`) | `400` | Sim (leitura) |
| `GET /api/v1/engines/{engineKey}` | `—` | `200 OK` (`EngineResponse`) | `400`, `404`, `422` | Sim (leitura) |
| `PUT /api/v1/engines/{engineKey}` | `UpdateEngineRequest` | `200 OK` (`EngineResponse`) | `400`, `404`, `409`, `422` | Condicional (via `version`) |

#### Exemplo `POST /api/v1/engines` (`CreateEngineRequest`)
```json
{
  "engineKey": "elegibilidade-credito",
  "name": "Elegibilidade de Crédito",
  "description": "Avalia elegibilidade inicial de limite de crédito para pessoa física.",
  "inputFields": [
    { "name": "idade", "type": "NUMBER", "required": true, "description": "Idade do solicitante em anos" },
    { "name": "rendaMensal", "type": "NUMBER", "required": true, "description": "Renda mensal declarada" },
    { "name": "scoreCredito", "type": "NUMBER", "required": true, "description": "Pontuação de score (0 a 1000)" }
  ],
  "outputFields": [
    { "name": "aprovado", "type": "BOOLEAN", "description": "Indica se foi aprovado" },
    { "name": "limiteSugerido", "type": "NUMBER", "description": "Limite sugerido em BRL" },
    { "name": "motivo", "type": "STRING", "description": "Justificativa da decisão" }
  ]
}
```

#### Exemplo Response `201 Created` / `200 OK` (`EngineResponse`)
```json
{
  "id": "01934a8b-7f21-7000-8a11-3c9f01a2b3c4",
  "engineKey": "elegibilidade-credito",
  "name": "Elegibilidade de Crédito",
  "description": "Avalia elegibilidade inicial de limite de crédito para pessoa física.",
  "inputFields": [
    { "name": "idade", "type": "NUMBER", "required": true, "description": "Idade do solicitante em anos" },
    { "name": "rendaMensal", "type": "NUMBER", "required": true, "description": "Renda mensal declarada" },
    { "name": "scoreCredito", "type": "NUMBER", "required": true, "description": "Pontuação de score (0 a 1000)" }
  ],
  "outputFields": [
    { "name": "aprovado", "type": "BOOLEAN", "description": "Indica se foi aprovado" },
    { "name": "limiteSugerido", "type": "NUMBER", "description": "Limite sugerido em BRL" },
    { "name": "motivo", "type": "STRING", "description": "Justificativa da decisão" }
  ],
  "latestPublishedVersion": null,
  "version": 0,
  "createdAt": "2026-11-20T17:15:00Z",
  "updatedAt": "2026-11-20T17:15:00Z"
}
```

#### Exemplo `PUT /api/v1/engines/{engineKey}` (`UpdateEngineRequest`)
- `engineKey` é imutável após o cadastro (identificado pela rota).
- Exige `version` (`Long >= 0`) para controle de concorrência otimista:
```json
{
  "name": "Elegibilidade de Crédito PF",
  "description": "Avalia elegibilidade inicial de crédito pessoal.",
  "inputFields": [
    { "name": "idade", "type": "NUMBER", "required": true, "description": "Idade do solicitante" }
  ],
  "outputFields": [
    { "name": "aprovado", "type": "BOOLEAN", "description": "Status de aprovação" }
  ],
  "version": 0
}
```

#### Mapeamento de Erros (`ProblemDetail` — RFC 9457)
| Status | `code` | Cenário |
| :--- | :--- | :--- |
| `400 Bad Request` | `VALIDATION_ERROR` | JSON malformado, campos obrigatórios nulos/em branco, `page`/`size` fora de faixa ou `FieldType` inválido |
| `404 Not Found` | `ENGINE_NOT_FOUND` | `engineKey` inexistente em `GET` ou `PUT` |
| `409 Conflict` | `RN-001` | Tentativa de cadastrar `engineKey` já existente |
| `409 Conflict` | `RN-011` | Alteração de contrato remove ou muda o tipo de campo referenciado pelo rascunho ativo |
| `409 Conflict` | `OPTIMISTIC_LOCK_CONFLICT` | `version` enviada no `PUT` diverge da versão persistida |
| `422 Unprocessable Entity` | `RN-001` | `engineKey` fora do padrão `kebab-case` (`3..64` caracteres) |
| `422 Unprocessable Entity` | `RN-002` | `inputFields` ou `outputFields` vazio (ou > 50 campos) |
| `422 Unprocessable Entity` | `DUPLICATE_CONTRACT_FIELD` | Nomes de campos duplicados (*case-insensitive*) em `inputFields` ou `outputFields` |
| `422 Unprocessable Entity` | `INVALID_CONTRACT_FIELD` | Identificador fora do padrão, tipo nulo, descrição > 255 chars ou elemento nulo no contrato |

---

### 2.3 Mensageria Kafka (KRaft)
- **Tópicos produzidos:** N/A na `US-001` *(tópico `plataforma-decisao.rules.published.v1` será introduzido na `US-004`)*.
- **Tópicos consumidos:** N/A na `US-001` *(consumo e heartbeat entram na `US-005` e `US-006`)*.
- **Partition Key / Retry / DLT / Idempotência:** N/A na `US-001`. O módulo `control-plane` não deve incluir dependência/autoconfiguração ativa de broker Kafka enquanto não houver produtores/consumidores reais, evitando exigir Kafka ativo para o CRUD inicial de motores.

---

### 2.4 Modelagem MongoDB
- **Banco / Coleção:** `plataforma_decisao_db` / `engines` (`EngineDocument`)
- **Estrutura do Documento:**
  - `_id`: `String` (UUID gerado na criação do agregado `DecisionEngine`)
  - `engineKey`: `String` (imutável após criação)
  - `name`: `String`
  - `description`: `String` (nullable)
  - `inputFields`: `List<InputFieldSubdocument>` (`{ name: String, type: String, required: boolean, description: String }`)
  - `outputFields`: `List<OutputFieldSubdocument>` (`{ name: String, type: String, description: String }`)
  - `latestPublishedVersion`: `Integer` (nullable — `null` enquanto nenhuma versão foi publicada)
  - `version`: `Long` (`@Version` para controle otimista)
  - `createdAt`: `Instant` UTC (`@CreatedDate`)
  - `updatedAt`: `Instant` UTC (`@LastModifiedDate`)
- **Índices Obrigatórios:**
  - `{ engineKey: 1 }` (`unique: true`, nome `idx_engines_engine_key_unique`) — garante `RN-001` atomicamente.
  - `{ createdAt: -1 }` (nome `idx_engines_created_at_desc`) — ordenação padrão paginada.
  - `{ name: 1 }` (nome `idx_engines_name`) — ordenação/busca por nome.
- **Migração / Retrocompatibilidade:** Coleção nova; `latestPublishedVersion: null` reflete `"Sem versão publicada"` na listagem (`CA-03`).

---

### 2.5 Impacto Frontend Angular 22+
- **Rotas (lazy-loaded):**
  - `/` -> redireciona para `/engines`
  - `/engines` (`EngineListPageComponent`)
  - `/engines/new` (`EngineFormPageComponent` — modo criação)
  - `/engines/:engineKey` (`EngineDetailPageComponent`)
  - `/engines/:engineKey/edit` (`EngineFormPageComponent` — modo edição)
- **Componentes Smart (`pages/`) & Presentational (`ui/`):**
  - **Pages:** `EngineListPageComponent`, `EngineDetailPageComponent`, `EngineFormPageComponent`.
  - **UI:** `EngineTableComponent`, `ContractFieldsEditorComponent` (editor dinâmico de campos de entrada/saída com adicionar/remover e toggle `required`), `EngineStatusBadgeComponent` (`Sem versão publicada` vs `vN`).
  - **Shared UI:** `ProblemDetailAlertComponent` (exibe título, detalhe e lista de erros de campo retornados pelo backend).
- **Store / Service (`data/`) & Signals:**
  - `EnginesApiService` usando `inject(HttpClient)`.
  - `EnginesStore` (`providedIn: 'root'`) gerenciando `engines`, `selectedEngine`, `pagination`, `loading`, `saving`, `error` (`ProblemDetail | null`) e `isEmpty` (`computed()`).
- **UX, Erros & Acessibilidade:**
  - Estados explícitos de `loading` (`aria-busy="true"`), `empty` (com botão "Cadastrar primeiro motor") e `error` (`role="alert"`).
  - Formulário tipado com `NonNullableFormBuilder` e `FormArray`; validação imediata do padrão `kebab-case` para `engineKey` na criação e campo `engineKey` bloqueado (`readonly`) na edição.
  - Associação explícita de `<label for="...">`, `aria-invalid`, `aria-describedby` e navegação completa por teclado nos botões de adicionar/remover campos do contrato.

---

### 2.6 Requisitos Não Funcionais (Segurança, Performance, Observabilidade)
- **Segurança & Validação:** validação na borda (Bean Validation no `control-plane`) + invariantes revalidadas no núcleo puro (`decision-core`). Limites explícitos: `name` (`3..100`), `description` (`<= 500`), `inputFields` e `outputFields` (`1..50` itens cada), `size` máximo de página (`100`). CORS liberando `http://localhost:4200` restrito ao perfil `local`.
- **Performance & Limites:** consultas paginadas suportadas por índices (`idx_engines_created_at_desc`, `idx_engines_engine_key_unique`); Virtual Threads habilitadas (`spring.threads.virtual.enabled=true`).
- **Observabilidade (Logs/Métricas/Tracing):** `CorrelationIdFilter` injetando `correlationId` no MDC e nos logs SLF4J (sem registrar payloads sensíveis); Spring Boot Actuator (`/actuator/health`) e OpenAPI (`/v3/api-docs`, `/swagger-ui.html` no perfil `local`).

---

### 2.7 Decomposição em Tarefas Técnicas
- [x] **T1 — Scaffold Maven Multi-Módulo & `decision-core` + Domínio `control-plane`:** criar `pom.xml` pai (Java 25, Spring Boot 4.2.0, Jackson 3, JUnit 6, PITest 1.30.2), implementar `EngineKey`, `FieldType`, `InputFieldDefinition`, `OutputFieldDefinition`, `EngineContract` no `decision-core`, e `DecisionEngine`, portas (`EngineRepositoryPort`, `EngineContractCompatibilityPort`), `IncompatibleContractChangeException` e `EngineManagementService` no `control-plane`.
- [x] **T2 — Persistência MongoDB (`control-plane`):** criar `EngineDocument`, `SpringDataEngineRepository`, índices (`idx_engines_engine_key_unique`, `idx_engines_created_at_desc`, `idx_engines_name`), `EnginePersistenceMapper` e `MongoEngineRepositoryAdapter` traduzindo `DuplicateKeyException` e `OptimisticLockingFailureException`.
- [x] **T3 — Camada Web REST & Config (`control-plane`):** implementar `EngineController`, DTOs `record`, `EngineWebMapper`, `GlobalExceptionHandler` (`ProblemDetail` RFC 9457, incluindo `409 RN-011`), `CorrelationIdFilter`, `LocalCorsConfig`, OpenAPI e `application.yml` / `application-local.yml`.
- [x] **T4 — Scaffold & Feature Frontend Angular 22+:** gerar app Angular Standalone + Zoneless + Vitest + StrykerJS + `proxy.conf.json`, estruturar `core/` e `shared/`, e implementar `features/engines/` (modelos, store com Signals, listagem paginada, detalhe e formulário com editor dinâmico de contrato).
- [x] **T5 — Qualidade Completa:** escrever cenários BDD (Camada 3 antes do código), unitários Java (JUnit 6 + AssertJ + Mockito) e Angular (Vitest), validar mutação no PITest (`>= 80%`) e StrykerJS (`>= 75%`), integração com Testcontainers (`MongoDBContainer` + `@ServiceConnection`) e jornada E2E crítica no Playwright.
- [x] **T6 — Documentação & Sync do Cofre:** atualizar `Produtos/plataforma-decisao/README.md`, `CHANGELOG.md`, `estado-sessao.md` e preencher Camada 4 da `US-001`.

---

## Camada 3 — Qualidade e Casos de Teste BDD (`garantir-qualidade`)

*(Nota: cenários de resiliência/idempotência Kafka e DLT são N/A nesta história, pois a mensageria inicia na `US-004`.)*

### 3.1 Cenários BDD (Gherkin)
```gherkin
Funcionalidade: Cadastro, listagem e atualização de motor de decisão e seu contrato

  Contexto:
    Dado que o Portal Único da Plataforma Interna de Decisão está operacional

  Cenário: CT-01 - Cadastrar motor de decisão com contrato completo válido (RN-001, RN-002)
    Dado que não existe motor cadastrado com a chave "elegibilidade-credito"
    Quando o usuário solicita o cadastro do motor "elegibilidade-credito" com nome "Elegibilidade de Crédito"
      E informa campos de entrada dos tipos NUMBER, STRING, BOOLEAN e LIST
      E informa ao menos 1 campo de saída válido
    Então o cadastro é aceito com status de criação (201) e referência de localização para "elegibilidade-credito"
    E o motor retorna sem versão publicada (latestPublishedVersion nulo) e versão inicial de controle 0

  Cenário: CT-02 - Listar motores cadastrados com contagem de contrato e status sem publicação
    Dado que existem motores cadastrados, incluindo "elegibilidade-credito" sem publicação e "alerta-fraude" já publicado na versão 2
    Quando o usuário consulta a listagem paginada de motores
    Então o Portal exibe "elegibilidade-credito" com a quantidade de campos de entrada e saída e status "Sem versão publicada"
    E exibe "alerta-fraude" com indicação de versão publicada "v2"

  Cenário: CT-03 - Consultar detalhes e editar metadados e contrato mantendo engineKey imutável
    Dado que existe o motor "elegibilidade-credito" na versão de controle 0
    Quando o usuário consulta os detalhes do motor "elegibilidade-credito"
      E atualiza seu nome e seus campos de contrato mantendo a versão de controle 0
    Então a atualização é confirmada (200) preservando "elegibilidade-credito" como engineKey imutável
    E a versão de controle otimista passa a ser 1

  Esquema do Cenário: CT-04 - Recusar cadastro com engineKey fora do padrão kebab-case ou limites de tamanho (RN-001)
    Quando o usuário tenta cadastrar um motor com engineKey "<engineKeyInvalido>" e contrato mínimo válido
    Então a solicitação deve ser recusada (422) com código "RN-001"
    E nenhum motor deve ser persistido para "<engineKeyInvalido>"

    Exemplos:
      | engineKeyInvalido                                                 |
      | ab                                                                |
      | a1234567890123456789012345678901234567890123456789012345678901234 |
      | Elegibilidade-Credito                                             |
      | alerta_fraude                                                     |
      | -motor                                                            |
      | motor-                                                            |
      | motor--duplo                                                      |
      | motor fraude                                                      |

  Esquema do Cenário: CT-05 - Aceitar engineKey exatamente nos limites válidos de tamanho e formato (RN-001)
    Quando o usuário cadastra um motor com engineKey "<engineKeyValido>" e contrato mínimo válido
    Então o cadastro deve ser aceito (201)

    Exemplos:
      | engineKeyValido                                                  |
      | abc                                                              |
      | a1-b2                                                            |
      | a123456789012345678901234567890123456789012345678901234567890123 |

  Cenário: CT-06 - Recusar cadastro com engineKey duplicado (RN-001)
    Dado que já existe um motor cadastrado com engineKey "elegibilidade-credito"
    Quando o usuário tenta cadastrar outro motor com o mesmo engineKey "elegibilidade-credito"
    Então a solicitação deve ser recusada com conflito (409) informando código "RN-001"
    E os dados do motor original "elegibilidade-credito" permanecem inalterados

  Esquema do Cenário: CT-07 - Recusar contrato sem mínimo obrigatório ou acima do limite máximo (RN-002)
    Quando o usuário solicita "<operacao>" de motor com <qtdEntradas> campos de entrada e <qtdSaidas> campos de saída
    Então a solicitação deve ser recusada (422) informando código "RN-002"

    Exemplos:
      | operacao   | qtdEntradas | qtdSaidas |
      | criação    | 0           | 1         |
      | criação    | 1           | 0         |
      | atualização| 0           | 1         |
      | atualização| 1           | 0         |
      | criação    | 51          | 1         |
      | criação    | 1           | 51        |

  Esquema do Cenário: CT-08 - Recusar campos duplicados no contrato ou nomes de campo inválidos
    Quando o usuário envia um contrato de motor contendo "<situacaoCampo>"
    Então a solicitação deve ser recusada (<statusHttp>) com código "<codigoErro>"

    Exemplos:
      | situacaoCampo                                           | statusHttp | codigoErro               |
      | campos de entrada duplicados "idade" e "Idade"          | 422        | DUPLICATE_CONTRACT_FIELD |
      | campos de saída duplicados "aprovado" e "APROVADO"      | 422        | DUPLICATE_CONTRACT_FIELD |
      | campo de entrada com identificador inválido "1campo"    | 422        | INVALID_CONTRACT_FIELD   |
      | campo de entrada com identificador inválido "campo-x"   | 422        | INVALID_CONTRACT_FIELD   |
      | campo com FieldType desconhecido                        | 400        | VALIDATION_ERROR         |

  Esquema do Cenário: CT-09 - Tratar recurso inexistente e limites inválidos de paginação
    Quando o usuário realiza a consulta "<acao>"
    Então o sistema deve responder com erro (<statusHttp>) e código "<codigoErro>"

    Exemplos:
      | acao                                            | statusHttp | codigoErro       |
      | obter detalhes do motor "motor-inexistente"     | 404        | ENGINE_NOT_FOUND |
      | atualizar o motor "motor-inexistente"           | 404        | ENGINE_NOT_FOUND |
      | listar motores com page=-1 e size=20            | 400        | VALIDATION_ERROR |
      | listar motores com page=0 e size=0              | 400        | VALIDATION_ERROR |
      | listar motores com page=0 e size=101            | 400        | VALIDATION_ERROR |

  Cenário: CT-10 - Impedir sobrescrita concorrente via controle otimista na atualização
    Dado que o motor "elegibilidade-credito" está na versão de controle 0
      E o Usuário A atualizou o motor elevando sua versão de controle para 1
    Quando o Usuário B tenta atualizar "elegibilidade-credito" enviando a versão obsoleta 0
    Então a solicitação do Usuário B deve ser recusada com conflito (409) e código "OPTIMISTIC_LOCK_CONFLICT"
    E as alterações do Usuário A permanecem preservadas

  Cenário: CT-11 - Exibir estado vazio e erros ProblemDetail de forma acessível no Portal Angular
    Dado que ainda não existem motores cadastrados
    Quando o usuário acessa a tela inicial de motores do Portal
    Então o Portal exibe o estado vazio com ação para cadastrar o primeiro motor
    Quando o usuário preenche o formulário e o backend retorna um erro ProblemDetail (409 ou 422)
    Então o Portal exibe o alerta acessível com a mensagem de erro sem apagar os dados preenchidos no formulário

  Cenário: CT-12 - Editar contrato no Portal mantendo engineKey somente leitura e acessibilidade por teclado
    Dado que existe o motor "elegibilidade-credito" cadastrado
    Quando o usuário abre a tela de edição do motor "elegibilidade-credito"
    Então o campo "engineKey" é apresentado como somente leitura
    E os campos de entrada e saída possuem rótulos associados e validação acessível permitindo adicionar, remover e salvar via teclado

  Cenário: CT-13 - Recusar alteração incompatível de contrato quando houver rascunho ativo (RN-011)
    Dado que existe o motor "elegibilidade-credito" na versão de controle 0 com o campo de entrada "rendaMensal"
      E existe um rascunho ativo referenciando o campo "rendaMensal"
    Quando o usuário tenta atualizar o contrato de "elegibilidade-credito" removendo ou alterando o tipo do campo "rendaMensal"
    Então a solicitação deve ser recusada com conflito (409) informando código "RN-011" e os campos impactados
    E o contrato atual do motor permanece inalterado
```

### 3.2 Matriz de Rastreabilidade
| Regra (`RN`) | Critério (`CA`) | Caso BDD (`CT`) | Camada de Teste Automatizado |
| :--- | :--- | :--- | :--- |
| `RN-001` | `CA-01`, `CA-02` | `CT-01`, `CT-04`, `CT-05`, `CT-06` | Unitário (`EngineKeyTest`, `EngineManagementServiceTest`) + WebMvc (`EngineControllerTest`) + Integração (`EngineControlPlaneIT`) |
| `RN-002` | `CA-01`, `CA-04` | `CT-01`, `CT-07`, `CT-08` | Unitário (`EngineContractTest`) + WebMvc (`EngineControllerTest`) + Integração (`EngineControlPlaneIT`) + Unitário Angular (`ContractFieldsEditor`) |
| `RN-011` | `CA-04` | `CT-13` | Unitário (`DecisionEngineTest`, `EngineManagementServiceTest`) + WebMvc (`EngineControllerTest`) + Integração real com rascunho (`US-002`) |
| `—` | `CA-03` | `CT-02`, `CT-09`, `CT-11` | Unitário (`MongoEngineRepositoryAdapterTest`) + WebMvc (`EngineControllerTest`) + Integração (`EngineControlPlaneIT`) + Vitest (`EngineListPage`, `EnginesStore`) + E2E (`Playwright`) |
| `—` | `CA-04` | `CT-03`, `CT-09`, `CT-10`, `CT-12` | Unitário (`DecisionEngineTest`, `EngineManagementServiceTest`) + WebMvc (`EngineControllerTest`) + Integração (`EngineControlPlaneIT`) + Vitest + E2E |

### 3.3 Alvos de Qualidade e Mutação
- **Testes Unitários Backend (JUnit 6 + AssertJ + Mockito):** invariantes de `EngineKey`, `EngineContract`, `DecisionEngine` e orquestração em `EngineManagementService` cobrindo fronteiras exatas (3 e 64 chars em `engineKey`; 1 e 50 campos em `EngineContract`; duplicidade *case-insensitive*).
- **Mutação Backend (PITest `1.30+`):** `>= 80%` (meta recomendada `>= 85%`) sobre `com.plataformadecisao.core.*` e `com.plataformadecisao.controlplane.engine.{domain,application}.*`.
- **Integração Backend (Testcontainers `MongoDBContainer("mongo:8")` + `@ServiceConnection`):** `*IT.java` validando índice único `idx_engines_engine_key_unique`, `@Version`, paginação/busca, serialização Jackson 3 (`Instant` UTC, enums) e respostas `ProblemDetail` RFC 9457.
- **Testes Unitários & Mutação Frontend (Vitest + StrykerJS):** specs para `EnginesStore`, `EnginesApiService`, `ContractFieldsEditorComponent`, `EngineListPageComponent` e `EngineFormPageComponent`, com StrykerJS `>= 75%` (meta recomendada `>= 80%`).
- **E2E (Playwright):** jornada principal (`CT-01` -> `CT-02` -> `CT-03`) e exibição acessível de erro `ProblemDetail` (`CT-11`).

### 3.4 Validação do Gate DoR (Checklist Aprovada em 2026-11-20)
- [x] **Camada 1 (Negócio):** narrativa clara, valor definido, critérios `CA-01`..`CA-04` objetivos e `RN-001`, `RN-002`, `RN-011` registradas em [regras-negocio.md](../../contexto/regras-negocio.md).
- [x] **Camada 2 (Técnica):** arquitetura multi-módulo ([ADR-0001](../../contexto/adrs/ADR-0001-arquitetura-multimodulo-control-execution-plane.md)), contratos REST/OpenAPI, modelagem/índices MongoDB, impactos Angular, RNFs e tarefas técnicas (`T1`..`T6`) completos.
- [x] **Camada 3 (BDD):** cenários `CT-01`..`CT-13` cobrindo feliz, regras (`RN-001`, `RN-002`, `RN-011`), limites, erros/concorrência e UX/acessibilidade com matriz de rastreabilidade preenchida.
- [x] **Fatiamento Vertical:** história independente (`US-001`) pronta para avançar para `historias/refinadas/`.

---

## Camada 4 — Registro de Entrega e Sincronização (`escrever-documentacao`)

### 4.1 Checklist Definition of Done (DoD)
- [x] Código backend/frontend implementado segundo padrões do Cofre (Java 25 + Spring Boot 4.2.0 Hexagonal; Angular 22.3.0 Standalone, Zoneless, Signals e `OnPush`)
- [x] Testes unitários verdes e limiares de mutação (PITest `>= 80%` / StrykerJS `>= 75%`) atendidos
- [x] Testes de integração Testcontainers (`MongoDB 8.0`) e Playwright E2E (mock e backend real) verdes
- [x] Executado e validado localmente (`rodar-projeto-local` com Docker Compose + Backend `:8080` + Frontend `:4200`)
- [x] `CHANGELOG.md` do projeto, `README.md`, referência REST em `docs/` e `estado-sessao.md` sincronizados

### 4.2 Evidências e Documentos Atualizados
- **Comandos executados / Scores observados:**
  - **Backend Unitários + Integração (`.\mvnw.cmd verify`):** `BUILD SUCCESS` (`109` testes passando, `0` falhas, `0` skips — `27` em `decision-core`, `77` unitários/`@WebMvcTest` em `control-plane` e `5` testes de integração em `EngineControlPlaneIT` com Testcontainers `mongo:8.0`).
  - **Mutação Backend (PITest `1.30.2`):**
    - `decision-core`: **97%** *mutation score* (`31/32` mutantes mortos, Line Coverage `68/70 = 97%`, `0` sem cobertura).
    - `control-plane`: **99%** *mutation score* (`71/72` mutantes mortos, Line Coverage `134/134 = 100%`, `0` sem cobertura).
  - **Frontend Unitários (`npm.cmd test`):** `13` arquivos / `40` testes Vitest passando (`0` falhas, `0` skips).
  - **Frontend Build (`npm.cmd run build`):** `Application bundle generation complete` (`0` erros).
  - **Mutação Frontend (`npm.cmd run test:mutation` — StrykerJS `10.1.1`):** **88,10%** *mutation score* (`444` mortos, `60` sobreviventes, `0` sem cobertura).
  - **Frontend E2E (`npm.cmd run test:e2e` — Playwright Chromium):** `2/2` cenários passando tanto com mock *stateful* quanto contra o backend real (`$env:E2E_LIVE_BACKEND='true'`) conectado ao MongoDB 8 (`CT-01 -> CT-02 -> CT-03 -> CT-12` com `page.reload()` e `CT-11` `409 RN-001` preservando formulário).
  - **Execução Local (`rodar-projeto-local`):** `check-prereqs.ps1` e `healthcheck-local.ps1 -Projeto plataforma-decisao` aprovados (`local-mongodb` `:27017` `healthy`, `local-kafka` `:9092` `healthy`, `local-kafka-ui` `:8085` `UP 200`, `local-mongo-express` `:8086` `Up`, `control-plane` `:8080/actuator/health` `UP 200`, Portal Angular `:4200` `UP 200`).
- **Arquivos atualizados no Projeto / Cofre:**
  - [README.md](../../README.md)
  - [CHANGELOG.md](../../CHANGELOG.md)
  - [contratos-rest-control-plane.md](../../docs/contratos-rest-control-plane.md)
  - [apps/backend/README.md](../../apps/backend/README.md)
  - [apps/frontend/README.md](../../apps/frontend/README.md)
  - [estado-sessao.md](../../contexto/estado-sessao.md)
