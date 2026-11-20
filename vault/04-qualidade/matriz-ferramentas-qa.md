---
tipo: qualidade
camada: 04-qualidade
status: ativo
atualizado_em: 2026-11-20
tags: [qa, ferramentas, pitest, stryker, testcontainers, vitest, playwright]
---

# Matriz de Ferramentas de QA

Referência rápida de qual ferramenta utilizar, onde aplicar e onde inspecionar os relatórios gerados. Consulte também [tech-stack.md](../02-arquitetura/tech-stack.md).

---

## Matriz Operacional

| Camada de Qualidade | Ferramenta | Escopo / Alvo | Comando Padrão | Local do Relatório |
| :--- | :--- | :--- | :--- | :--- |
| **Especificação BDD** | Gherkin (PT-BR) | Camada 3 das histórias (`US-XXX`) | Revisão via skill `garantir-qualidade` | `Produtos/<projeto>/historias/.../US-XXX.md` |
| **Unitário Backend** | JUnit 6 + AssertJ + Mockito | `domain`, `application`, mappers, validadores | `./mvnw test` *(em `Produtos/<projeto>/apps/backend`)* | `Produtos/<projeto>/apps/backend/target/surefire-reports/` |
| **Mutação Backend** | PITest `1.30+` (`pitest-maven` + `pitest-junit5-plugin`) | Classes `domain.*` e `application.*` | `./mvnw test-compile org.pitest:pitest-maven:mutationCoverage` | `Produtos/<projeto>/apps/backend/target/pit-reports/` |
| **Integração Backend** | Testcontainers (`mongo:8`, `apache/kafka`) + Awaitility | Repositories MongoDB, Producers/Consumers Kafka, API REST | `./mvnw verify` *(com `*IT.java`)* | `Produtos/<projeto>/apps/backend/target/failsafe-reports/` |
| **Unitário Frontend** | Vitest + Angular TestBed / Testing Library | Stores com Signals, serviços HTTP, pipes, componentes UI | `npm test` *(em `Produtos/<projeto>/apps/frontend`)* | Terminal / `Produtos/<projeto>/apps/frontend/coverage/` |
| **Mutação Frontend** | StrykerJS + `@stryker-mutator/vitest-runner` | `src/app/**/*.ts` (excluindo specs e bootstrapping) | `npm run test:mutation` | `Produtos/<projeto>/apps/frontend/reports/mutation/mutation.html` |
| **E2E Fullstack** | Playwright | Fluxos completos UI Angular -> API Spring -> Mongo/Kafka | `npx playwright test` *(em `Produtos/<projeto>/apps/frontend`)* | `Produtos/<projeto>/apps/frontend/playwright-report/` |
