# Backend (`apps/backend/`) — Java 25 + Spring Boot 4.2.0

Reactor Maven multi-módulo da **Plataforma Interna de Decisão** (conforme [ADR-0001](../../contexto/adrs/ADR-0001-arquitetura-multimodulo-control-execution-plane.md)), utilizando **Java 25 LTS**, **Spring Boot 4.2.0**, **Spring Data MongoDB**, **Jackson 3** (`tools.jackson.*`), **JUnit 6** e **PITest 1.30.2**.

---

## Estrutura Multi-Módulo (Arquitetura Hexagonal)

```text
apps/backend/
├── pom.xml                        # Reactor pai (Java 25, Spring Boot 4.2.0, PITest 1.30.2)
├── mvnw / mvnw.cmd                # Maven Wrapper
├── decision-core/                 # Núcleo puro Java 25 (zero dependências Spring/Mongo/Jackson)
│   └── src/main/java/com/plataformadecisao/core/
│       ├── engine/                # EngineKey, EngineContract, FieldType, definições e exceções
│       ├── rule/                  # RuleDefinition, DecisionTableDefinition, DecisionRule, RuleCondition, HitPolicy, ConditionOperator, NumericValues, RuleContractValidator
│       └── evaluation/            # InputPayloadValidator, DecisionTableEvaluator, RuleEvaluator e Traces de avaliação
└── control-plane/                 # Portal API (:8080) — Arquitetura Hexagonal
    └── src/main/java/com/plataformadecisao/controlplane/
        ├── ControlPlaneApplication.java
        ├── engine/                # US-001: Motores e contratos (/api/v1/engines)
        ├── ruleset/               # US-002: Rascunhos (DRAFT) de Tabela de Decisão (/api/v1/engines/{engineKey}/draft) e compatibilidade RN-011
        └── sandbox/               # US-003: Simulação stateless/read-only no Sandbox (/api/v1/engines/{engineKey}/simulate)
```

---

## Endpoints e Documentação (Control Plane `:8080`)

- `POST /api/v1/engines` — Cadastra motor e contrato de entrada/saída (`201 Created` + header `Location`)
- `GET /api/v1/engines?page=0&size=20&sort=createdAt,desc&search=` — Lista motores paginados
- `GET /api/v1/engines/{engineKey}` — Consulta detalhes do motor
- `PUT /api/v1/engines/{engineKey}` — Atualiza metadados e contrato (controle otimista via `version` e proteção de rascunho ativo `409 RN-011`)
- `GET /api/v1/engines/{engineKey}/draft` — Consulta o rascunho (`DRAFT`) ativo de Tabela de Decisão do motor (`200 OK` ou `404 DRAFT_NOT_FOUND`)
- `PUT /api/v1/engines/{engineKey}/draft` — Cria (`version: null`) ou atualiza (`version >= 0`) o rascunho de Tabela de Decisão validando contrato (`RN-003`), operadores/tipos (`RN-012`) e fallback único (`RN-004`)
- `POST /api/v1/engines/{engineKey}/simulate` — Executa simulação *stateless* e *read-only* contra `DRAFT` (padrão) ou `PUBLISHED`, retornando saída, rastro de condições e `evaluationTimeMs` (`RN-004`, `RN-005`, `RN-009`, `RN-012`)
- **OpenAPI / Swagger UI (perfil `local`):** `/v3/api-docs` e `/swagger-ui.html`
- **Actuator Health:** `/actuator/health`
- **Erros:** `ProblemDetail` (RFC 9457, `application/problem+json`) com `code`, `correlationId`, `timestamp` e `errors`.

---

## Comandos Padrão (PowerShell com JDK 25)

Caso `JAVA_HOME` global aponte para outra versão, exporte o JDK 25 na sessão antes de executar o wrapper:

```powershell
$env:JAVA_HOME = 'C:\Program Files\Java\jdk-25'
$env:Path = "$env:JAVA_HOME\bin;$env:Path"
```

- **Rodar localmente (perfil `local`):** `.\mvnw.cmd -pl decision-core install "-DskipTests"; .\mvnw.cmd -pl control-plane spring-boot:run "-Dspring-boot.run.profiles=local"`
- **Testes unitários e WebMvc (`*Test.java`):** `.\mvnw.cmd test`
- **Testes unitários + integração Testcontainers (`*IT.java`, requer Docker):** `.\mvnw.cmd verify`
- **Testes de mutação (PITest):** `.\mvnw.cmd test-compile org.pitest:pitest-maven:mutationCoverage`
- **Empacotamento:** `.\mvnw.cmd package "-DskipTests"`

---

## Qualidade Validada (`US-001`, `US-002` e `US-003`)

- **Testes Unitários & `@WebMvcTest` (`.\mvnw.cmd test`):** `136` testes passando (`44` em `decision-core` + `92` em `control-plane`), `0` falhas, `0` skips.
- **Testes de Mutação PITest:**
  - `decision-core`: **90%** *mutation score* (`217/241` mutantes mortos, Line Coverage `545/560 = 97%`).
  - `control-plane`: **94%** *mutation score* (`110/117` mutantes mortos, Line Coverage `299/299 = 100%`, `0` sem cobertura).
- **Testes de Integração Testcontainers (`.\mvnw.cmd verify` — `EngineControlPlaneIT`, `RuleDraftControlPlaneIT` e `SandboxControlPlaneIT` com `mongo:8` real):** `9` testes passando (`0` falhas, `0` skips) validando índices MongoDB (`engines` e `rule_drafts`), precisão `BigDecimal`/`Decimal128`, controle otimista (`409 OPTIMISTIC_LOCK_CONFLICT`), bloqueio cruzado `409 RN-011`, simulação Sandbox *read-only* e erros `ProblemDetail` RFC 9457.
- **Pureza Hexagonal:** `0` imports proibidos (`org.springframework`, `tools.jackson`, `com.fasterxml`, `jakarta.`) no núcleo e domínio/aplicação.
