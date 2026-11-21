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
│       └── engine/                # EngineKey, EngineContract, FieldType, definições e exceções
└── control-plane/                 # Portal API (:8080) — Arquitetura Hexagonal
    └── src/main/java/com/plataformadecisao/controlplane/
        ├── ControlPlaneApplication.java
        └── engine/
            ├── domain/            # DecisionEngine, EnginePage, portas in/out e exceções puras
            ├── application/       # EngineManagementService
            ├── adapter/
            │   ├── in/web/        # EngineController, GlobalExceptionHandler, CorrelationIdFilter, mapper, DTOs
            │   └── out/persistence/ # EngineDocument, SpringDataEngineRepository, MongoEngineRepositoryAdapter
            └── config/            # EngineBeanConfig, MongoAuditingConfig, LocalCorsConfig, OpenApiConfig
```

---

## Endpoints e Documentação (Control Plane `:8080`)

- `POST /api/v1/engines` — Cadastra motor e contrato de entrada/saída (`201 Created` + header `Location`)
- `GET /api/v1/engines?page=0&size=20&sort=createdAt,desc&search=` — Lista motores paginados
- `GET /api/v1/engines/{engineKey}` — Consulta detalhes do motor
- `PUT /api/v1/engines/{engineKey}` — Atualiza metadados e contrato (controle otimista via `version`)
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

## Qualidade Validada (Fase 5 — `US-001`)

- **Testes Unitários & `@WebMvcTest` (`.\mvnw.cmd test`):** `104` testes passando (`27` em `decision-core` + `77` em `control-plane`), `0` falhas, `0` skips.
- **Testes de Mutação PITest:**
  - `decision-core`: **97%** *mutation score* (`31/32` mutantes mortos, `0` sem cobertura).
  - `control-plane`: **99%** *mutation score* (`71/72` mutantes mortos, `0` sem cobertura).
- **Testes de Integração Testcontainers (`.\mvnw.cmd verify` — `EngineControlPlaneIT` com `mongo:8.0` real):** `5` testes passando (`0` falhas, `0` skips) validando índices MongoDB (`idx_engines_engine_key_unique`, `idx_engines_created_at_desc`, `idx_engines_name`), jornada `CT-01 -> CT-02 -> CT-03`, `CT-06` (`409 RN-001`), `CT-10` (`409 OPTIMISTIC_LOCK_CONFLICT`) e erros `ProblemDetail` RFC 9457.
- **Pureza Hexagonal:** `0` imports proibidos (`org.springframework`, `tools.jackson`, `com.fasterxml`, `jakarta.`) no núcleo e domínio/aplicação.
