# Java 25 LTS e Spring Boot 4.1.x — Padrões e Cuidados Críticos

Referência prática para evitar armadilhas comuns na geração de código Java 25 + Spring Boot 4.

---

## 1. Java 25 LTS na Prática

- **Compiler:** configure no `pom.xml` `<maven.compiler.release>25</maven.compiler.release>` e `<java.version>25</java.version>`.
- **Records imutáveis:** use para DTOs REST, eventos, Commands, Queries e Value Objects (ex.: `public record Money(BigDecimal amount, Currency currency)` com validação no *compact constructor*).
- **Sealed types + Pattern Matching em `switch`:** modele estados finitos e resultados de domínio com exaustividade verificada pelo compilador.
- **Virtual Threads:** habilite em `application.yml` quando I/O bloqueante estiver presente:
  ```yaml
  spring:
    threads:
      virtual:
        enabled: true
  ```

---

## 2. Mudanças Críticas do Spring Boot 4.x (Atenção!)

1. **Jackson 3 (`tools.jackson.*`):**
   - O Spring Boot 4 adota **Jackson 3**, cujo pacote base é **`tools.jackson`** (e não `com.fasterxml.jackson`).
   - Prefira injetar `tools.jackson.databind.json.JsonMapper` (imutável e thread-safe via builder) quando precisar serializar/desserializar JSON manualmente.
   - Datas ISO-8601 já são o padrão moderno em Jackson 3.
2. **Starters Modulares:**
   - Spring Boot 4 modularizou auto-configurações e starters. Declare explicitamente os starters exatos necessários no `pom.xml` (`spring-boot-starter-webmvc`, `spring-boot-starter-validation`, `spring-boot-starter-data-mongodb`, `spring-boot-starter-kafka`, `spring-boot-starter-actuator`, além dos respectivos `*-test` quando aplicável).
3. **JUnit 6 e Maven Surefire/Failsafe:**
   - Spring Boot 4 utiliza **JUnit 6**. Garanta `maven-surefire-plugin` e `maven-failsafe-plugin` na versão `3.5.x+` (mínimo `3.0.0+`).
4. **Testes Web no Spring Boot 4:**
   - Utilize `RestTestClient` ou `MockMvcTester` / `@WebMvcTest` conforme o starter web utilizado, verificando os pacotes oficiais do `spring-boot-starter-webmvc-test`.

---

## 3. Tratamento Global de Erros (`ProblemDetail` — RFC 9457)

- Habilite no `application.yml`:
  ```yaml
  spring:
    mvc:
      problemdetails:
        enabled: true
  ```
- Crie um `@RestControllerAdvice` traduzindo exceções de domínio para `ProblemDetail` com propriedades extras padronizadas (`code`, `correlationId`, `timestamp`, `errors`).

---

## 4. Actuator e CORS Local

- Exponha `/actuator/health` (com `show-details: when-authorized` ou `always` em perfil `local`).
- Configure CORS para `http://localhost:4200` apenas em `application-local.yml` ou via propriedade externalizada (`app.cors.allowed-origins`).
