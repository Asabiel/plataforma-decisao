# Changelog — Plataforma Interna de Decisão

Todas as mudanças funcionais e técnicas deste projeto serão documentadas aqui seguindo o padrão [Keep a Changelog](https://keepachangelog.com/pt-BR/1.1.0/).

## [Unreleased]

### Added
- Estrutura inicial do projeto `plataforma-decisao` em `Produtos/plataforma-decisao/`.
- Definição de Visão do Produto, Personas (`PER-01` a `PER-03`), Glossário de Domínio, Regras de Negócio (`RN-001` a `RN-012`), Épicos (`EP-001`, `EP-002`), ADRs (`ADR-0001`, `ADR-0002`) e Histórias de Usuário (`US-001` a `US-006`).
- **`US-001` — Cadastro, listagem e atualização de motores de decisão e contratos de entrada/saída:**
  - **Backend (`apps/backend/`):** Reactor Maven multi-módulo (Java 25 + Spring Boot 4.2.0 + Jackson 3) com `decision-core` puro (`EngineKey`, `FieldType`, `InputFieldDefinition`, `OutputFieldDefinition`, `EngineContract`) e `control-plane` hexagonal (`DecisionEngine`, `EngineManagementService`, `EngineContractCompatibilityPort` para `RN-011`, `MongoEngineRepositoryAdapter` com índices em `plataforma_decisao_db.engines`, `EngineController` em `/api/v1/engines`, `GlobalExceptionHandler` RFC 9457 `ProblemDetail` e `CorrelationIdFilter`).
  - **Frontend (`apps/frontend/`):** Aplicação Angular 22.3.0 (Standalone, Zoneless, Signals, `ChangeDetectionStrategy.OnPush`) com `EnginesStore`, `EnginesApiService`, `EngineListPageComponent`, `EngineDetailPageComponent`, `EngineFormPageComponent`, `ContractFieldsEditorComponent`, `EngineTableComponent`, `EngineStatusBadgeComponent` e `ProblemDetailAlertComponent`.
  - **Qualidade & Documentação (`US-001`):** `104` testes unitários/WebMvc + `5` testes de integração Testcontainers (`EngineControlPlaneIT` com MongoDB 8), PITest (`97%` em `decision-core` e `99%` em `control-plane`), `40` testes unitários Vitest (`13` specs), StrykerJS (`88,10%`), Playwright E2E (`2` fluxos em Chromium) e referência REST em `docs/contratos-rest-control-plane.md`.
