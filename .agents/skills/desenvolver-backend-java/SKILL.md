---
name: desenvolver-backend-java
description: >-
  Desenvolve aplicações e funcionalidades backend em Java 25 LTS e Spring Boot 4.1.x
  (última GA) com Arquitetura Hexagonal, Spring Data MongoDB, Spring for Apache Kafka 4.x
  (KRaft) e Jackson 3. Use quando o usuário pedir para criar o projeto backend, implementar
  endpoints REST, casos de uso, persistência MongoDB ou produtores/consumidores Kafka.
---

# Desenvolver Backend Java (Java 25 + Spring Boot 4 + MongoDB + Kafka)

Esta habilidade orienta a construção de serviços backend limpos, testáveis e modulares exclusivamente dentro da pasta do projeto alvo em `Produtos/<slug-do-projeto>/apps/backend/`, a partir de histórias refinadas.

---

## Contexto Obrigatório a Carregar (Progressive Disclosure)

1. A história alvo em `Produtos/<slug>/historias/refinadas/` (ou `em-desenvolvimento/`).
2. [tech-stack.md](../../../vault/02-arquitetura/tech-stack.md) e [padroes-arquitetura.md](../../../vault/02-arquitetura/padroes-arquitetura.md).
3. [convencoes-codigo.md](../../../vault/02-arquitetura/convencoes-codigo.md) e [guia-openapi-rest.md](../../../vault/02-arquitetura/contratos/guia-openapi-rest.md).
4. Carregue as referências especializadas desta skill conforme o escopo da tarefa:
   - Sempre leia [java25-springboot4.md](./references/java25-springboot4.md).
   - Se tocar persistência: leia [mongodb-padroes.md](./references/mongodb-padroes.md).
   - Se tocar mensageria: leia [kafka-padroes.md](./references/kafka-padroes.md) e [guia-asyncapi-kafka.md](../../../vault/02-arquitetura/contratos/guia-asyncapi-kafka.md).

---

## Passo a Passo Operacional

1. **Verificar DoR e Ciclo de Vida:**
   - Confirme o projeto alvo (`Produtos/<slug>/`). Nunca gere código na raiz ou em outro projeto.
   - Confirme que a história possui Camada 1, Camada 2 e Camada 3 (BDD) preenchidas antes de escrever código. Se ainda estiver em `refinadas/`, mova para `Produtos/<slug>/historias/em-desenvolvimento/` e atualize `status: em-desenvolvimento` no frontmatter.

2. **Scaffold Inicial (se `Produtos/<slug>/apps/backend/` ainda não tiver `pom.xml`):**
   - Verifique a versão patch GA mais recente da linha **Spring Boot 4.1.x** (ou superior GA estável) no `start.spring.io` ou Maven Central antes de gerar o `pom.xml`.
   - Gere o projeto Maven dentro de `Produtos/<slug>/apps/backend/` com **Maven Wrapper (`./mvnw`)**, `--release 25`, Spring Web MVC, Validation, Spring Data MongoDB, Spring for Apache Kafka, Actuator, springdoc-openapi e dependências de teste (JUnit 6, Testcontainers, Awaitility) + plugin PITest (`1.30+`).
   - Configure `src/main/resources/application.yml` e `application-local.yml` compatíveis com `infra/local/docker-compose.yml`, usando o banco MongoDB isolado (`<slug>_db`) e tópicos Kafka com prefixo do projeto (`<slug>.*`).

3. **Implementar de Dentro para Fora (Arquitetura Hexagonal):**
   - **Domínio (`domain/`):** modele Value Objects e Entidades usando `record`, `sealed interface`, validações de invariantes e exceções de domínio puras — **zero imports de Spring/Mongo/Kafka**.
   - **Aplicação (`application/`):** implemente os UseCases coordenando domínio e portas de saída (`out`).
   - **Adapters de Saída (`adapter/out/`):** implemente persistência MongoDB (com índices e mappers dedicados) e producers Kafka (com envelope padrão e `correlationId`).
   - **Adapters de Entrada (`adapter/in/`):** implemente Controllers REST com DTOs `record`, Bean Validation, mapeamento global de `ProblemDetail` (RFC 9457) e `@KafkaListener` com idempotência + `@RetryableTopic`.

4. **Testar Durante o Desenvolvimento:**
   - Escreva testes unitários para domínio e casos de uso junto com a implementação, seguindo os cenários `CT-XX` da história.
   - Rode `./mvnw test` (e `./mvnw verify` quando houver testes de integração `*IT.java`).

5. **Validar e Encaminhar:**
   - Confirme build limpo, testes verdes e aderência aos contratos da história.
   - Recomende acionar `garantir-qualidade` para auditoria de testes unitários, execução de mutação no PITest e testes de integração completos.

---

## Referências Especializadas

- [Java 25 LTS e Spring Boot 4.1.x](./references/java25-springboot4.md)
- [Padrões Spring Data MongoDB](./references/mongodb-padroes.md)
- [Padrões Spring for Apache Kafka 4.x (KRaft)](./references/kafka-padroes.md)

---

## Critérios de Validação

- `./mvnw test` (e `./mvnw verify` se aplicável) executa com exit code `0`.
- Nenhuma classe em `domain/` importa frameworks externos (`org.springframework.*`, `tools.jackson.*`).
- Contratos REST (`ProblemDetail`, status codes) e Kafka (tópicos, key, idempotência) correspondem à Camada 2 da história.
