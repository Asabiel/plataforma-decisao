---
tipo: arquitetura
camada: 02-arquitetura
status: ativo
atualizado_em: 2026-11-20
tags: [arquitetura, hexagonal, clean-architecture, angular, kafka, mongodb]
---

# Padrões de Arquitetura

Este documento estabelece os padrões arquiteturais estruturantes para Backend (Java 25 / Spring Boot 4) e Frontend (Angular 22+), garantindo baixo acoplamento, testabilidade elevada (inclusive para testes de mutação) e evolução modular.

---

## 1. Visão Macro (Arquitetura de Containers)

```mermaid
flowchart LR
    User["Usuário (Browser)"] -->|"HTTP / SPA (:4200)"| FE["Frontend Angular 22+<br/>Standalone + Signals + Zoneless"]
    FE -->|"REST JSON /api/v1 (:8080)"| BE["Backend Spring Boot 4.1.x<br/>Java 25 + Arquitetura Hexagonal"]
    BE -->|"Spring Data MongoDB (:27017)"| DB[("MongoDB 8<br/>Agregados + Idempotência")]
    BE -->|"Kafka 4 KRaft (:9092)"| K["Apache Kafka 4.2.2<br/>Eventos de Domínio + DLT"]
    K -->|"Consumer Listener"| BE
```

---

## 2. Backend: Arquitetura Hexagonal (Ports & Adapters) por Contexto

Cada domínio/bounded context (ex.: `pedido`, `pagamento`, `catalogo`) é organizado de forma coesa isolando o núcleo de negócio de frameworks e infraestrutura:

```text
src/main/java/com/<org>/<app>/<contexto>/
├── domain/
│   ├── model/          # Entidades, Value Objects (records), Enums, Sealed Types
│   ├── event/          # Eventos internos / de domínio puros
│   ├── exception/      # Exceções de domínio sem dependência de HTTP/Spring
│   └── port/
│       ├── in/         # Portas de entrada (UseCases / Commands / Queries)
│       └── out/        # Portas de saída (Repositories, EventPublishers)
├── application/
│   └── service/        # Implementação dos UseCases orquestrando domínio e portas de saída
└── adapter/
    ├── in/
    │   ├── web/        # Controllers REST, DTOs request/response, mappers, ProblemDetail
    │   └── messaging/  # @KafkaListener consumers, payload DTOs, idempotência
    └── out/
        ├── persistence/# @Document MongoDB, Spring Data Repositories, PersistenceAdapters
        └── messaging/  # KafkaTemplate producers, event envelope mappers
```

### Regras Inegociáveis da Arquitetura Hexagonal
1. **Domínio 100% puro:** pacotes em `domain/` não podem importar `org.springframework.*`, `tools.jackson.*`, `jakarta.servlet.*` ou drivers de Mongo/Kafka.
2. **Inversão de dependência:** `application/` depende somente de `domain/`. Os `adapter/` dependem de `domain/` e `application/` (nunca o inverso).
3. **Separação Model vs Persistence/DTO:** nunca exponha entidades `@Document` diretamente em Controllers REST ou mensagens Kafka; use DTOs/Records imutáveis nas bordas com mappers explícitos.
4. **Confiabilidade na mensageria:** sempre considere **idempotência** no consumidor e consistência entre gravação no MongoDB e publicação no Kafka (ex.: Outbox Pattern para fluxos críticos).

---

## 3. Frontend: Arquitetura Orientada a Features (Angular 22+)

```text
src/app/
├── core/               # Singletons: interceptors, guards, config, error handling, layout shell
├── shared/             # Componentes UI reutilizáveis puros, pipes, diretivas, utilitários
└── features/
    └── <feature>/
        ├── models/     # Interfaces/Types alinhados aos contratos OpenAPI
        ├── data/       # Serviços HTTP tipados e stores com Signals
        ├── ui/         # Presentational components (input/output, sem chamadas HTTP)
        ├── pages/      # Smart components roteados (conectam store/serviço à UI)
        └── <feature>.routes.ts
```

### Regras Inegociáveis no Frontend
1. **100% Standalone & Zoneless:** sem `NgModule`; use `provideZonelessChangeDetection()` (ou padrão zoneless do Angular 22+) e `ChangeDetectionStrategy.OnPush`.
2. **Signals como padrão reativo:** prefira `signal()`, `computed()`, `input()`, `output()` e `resource`/`httpResource` ao invés de `BehaviorSubject` manual para estado síncrono de tela.
3. **Smart vs Presentational:** componentes de `ui/` recebem dados via `input()` e emitem eventos via `output()`, tornando-os triviais de testar no Vitest e no StrykerJS.
4. **Resiliência de UX:** toda chamada assíncrona deve modelar explicitamente os estados `loading`, `success`, `empty` e `error` (interpretando `ProblemDetail` RFC 9457 do backend).

---

## 4. Evolução Arquitetural

Sempre que uma decisão introduzir novo padrão, trade-off relevante ou exceção às regras acima, documente via ADR usando [_template-adr.md](./adrs/_template-adr.md).
