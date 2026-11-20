# Backend (`apps/backend/`) — Java 25 + Spring Boot 4

Este diretório receberá o projeto backend **Java 25 LTS + Spring Boot 4.1.x** (última GA) com Spring Data MongoDB, Spring for Apache Kafka 4.x e Maven Wrapper (`./mvnw`) ao desenvolver as primeiras histórias técnicas deste produto usando a skill [desenvolver-backend-java](../../../../.agents/skills/desenvolver-backend-java/SKILL.md).

---

## Estrutura Hexagonal Prevista

```text
apps/backend/
├── pom.xml
├── mvnw / mvnw.cmd
└── src/
    ├── main/java/com/<org>/<app>/<contexto>/
    │   ├── domain/
    │   ├── application/
    │   └── adapter/
    │       ├── in/ (web, messaging)
    │       └── out/ (persistence, messaging)
    └── test/java/com/<org>/<app>/
        ├── *Test.java        # Testes unitários (JUnit 6 + AssertJ + Mockito)
        └── *IT.java          # Testes de integração (Testcontainers + Awaitility)
```

---

## Comandos Padrão (Após Scaffold)

- **Rodar localmente:** `./mvnw spring-boot:run -Dspring-boot.run.profiles=local`
- **Testes unitários:** `./mvnw test`
- **Testes unitários + integração:** `./mvnw verify`
- **Testes de mutação (PITest):** `./mvnw test-compile org.pitest:pitest-maven:mutationCoverage`
