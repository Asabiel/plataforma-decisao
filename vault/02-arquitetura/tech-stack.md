---
tipo: arquitetura
camada: 02-arquitetura
status: ativo
atualizado_em: 2026-11-20
tags: [stack, java25, spring-boot-4, mongodb, kafka, angular22]
---

# Stack Tecnológica Oficial

Este documento define as versões e ferramentas oficiais adotadas no repositório (referência de Novembro/2026). Mudanças de versão major ou substituição de stack devem ser registradas em uma nova ADR em [adrs/](./adrs/_template-adr.md).

---

## 1. Backend (`Produtos/<projeto>/apps/backend/`)

| Componente | Tecnologia / Versão Alvo | Racional e Notas Críticas |
| :--- | :--- | :--- |
| **Linguagem / Runtime** | **Java 25 LTS** | Records, sealed interfaces, pattern matching, Stream Gatherers e Virtual Threads (`spring.threads.virtual.enabled=true`). |
| **Framework** | **Spring Boot 4.1.x** *(última GA disponível no scaffold)* | Baseado em Spring Framework 7 e Jakarta EE 11; starters modulares; Class-File API compatível nativamente com Java 25. |
| **Serialização JSON** | **Jackson 3** (`tools.jackson.*`) | Padrão do Spring Boot 4 (`JsonMapper` imutável). Evitar misturar `com.fasterxml.jackson` salvo dependência transitiva isolada. |
| **Persistência** | **Spring Data MongoDB** + **MongoDB 8.x** | Persistência orientada a documentos, índices declarativos, auditoria e versionamento otimista (`@Version`). |
| **Mensageria** | **Spring for Apache Kafka 4.x** | Clientes Apache Kafka 4.x **KRaft-only** (sem ZooKeeper), `@RetryableTopic` e Dead Letter Topics (`*.dlt`). |
| **Build Tool** | **Maven Wrapper (`./mvnw`)** *(padrão inicial)* | Plugin compiler com `--release 25`, Surefire/Failsafe `>= 3.5.x` para JUnit 6. |
| **Documentação de API** | **springdoc-openapi** (OpenAPI 3.1) | Geração de especificação e Swagger UI em ambiente local. |
| **Observabilidade** | **Spring Boot Actuator** + **Micrometer** | Health probes (`/actuator/health`), métricas e correlation ID em logs. |

> **Nota sobre Scaffold:** Ao gerar o primeiro projeto em `Produtos/<projeto>/apps/backend/`, verifique no `start.spring.io` ou Maven Central a versão patch GA mais recente da linha Spring Boot `4.1.x` (ou superior estável caso `4.2.x` já seja GA no momento do uso).

---

## 2. Dados e Mensageria (`infra/local/`)

| Componente | Imagem / Versão | Papel |
| :--- | :--- | :--- |
| **Banco de Dados** | `mongo:8` | Banco NoSQL principal para agregados de domínio e controle de idempotência. |
| **Message Broker** | `apache/kafka:4.2.2` | Broker em modo **KRaft single-node** (`broker,controller`), sem ZooKeeper. |
| **UI de Kafka** | `ghcr.io/kafbat/kafka-ui:latest` | Inspeção visual de tópicos, mensagens e consumer groups (`http://localhost:8085`). |
| **UI de MongoDB** | `mongo-express:latest` | Inspeção visual de bancos, coleções e documentos (`http://localhost:8086`). |

---

## 3. Frontend (`Produtos/<projeto>/apps/frontend/`)

| Componente | Tecnologia / Versão Alvo | Racional e Notas Críticas |
| :--- | :--- | :--- |
| **Framework** | **Angular 22.x** *(última versão estável)* | Standalone Components obrigatórios, arquitetura **Zoneless**, `ChangeDetectionStrategy.OnPush` e Signals como primitiva reativa padrão. |
| **Build System** | **@angular/build** (esbuild + Vite) | Builds rápidos e suporte nativo moderno ao ecossistema Vite/Vitest. |
| **Linguagem** | **TypeScript** (`strict: true`) | Tipagem estrita, zero `any` injustificado, `strictTemplates: true`. |
| **Estilização** | CSS moderno / SCSS modular | Design tokens via CSS Custom Properties e layout responsivo acessível. |

---

## 4. Qualidade, Testes e Mutação

| Camada | Ferramenta Padrão | Observações |
| :--- | :--- | :--- |
| **Unitário Backend** | **JUnit 6** + **AssertJ** + **Mockito** | Padrão nativo do Spring Boot 4; asserções fluentes e expressivas. |
| **Mutação Backend** | **PITest 1.30+** (`pitest-maven` + `pitest-junit5-plugin`) | Suporte completo a bytecode Java 25 e JUnit Platform. |
| **Integração Backend** | **Testcontainers** (`MongoDBContainer`, `KafkaContainer`) + **Awaitility** | Integrado via `@ServiceConnection` do Spring Boot; sem `Thread.sleep`. |
| **Unitário Frontend** | **Vitest** + Angular TestBed / Testing Library | Alinhado ao runner nativo moderno do Angular 21+/22+. |
| **Mutação Frontend** | **StrykerJS** (`@stryker-mutator/vitest-runner` + `typescript-checker`) | `coverageAnalysis: "perTest"` para execução rápida e focada. |
| **Testes E2E** | **Playwright** | Testes ponta a ponta em navegador real com seletores acessíveis (`getByRole`, `getByLabel`). |
