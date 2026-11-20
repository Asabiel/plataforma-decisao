# Automação de Testes — Integração (Testcontainers) e E2E (Playwright)

Padrões para validar persistência real, mensageria Kafka KRaft, APIs REST e fluxos completos no navegador.

---

## 1. Backend: Testes de Integração (`*IT.java`) com Testcontainers

Prefira containers reais via `spring-boot-testcontainers` e `@ServiceConnection` (dispensa configurações manuais de URL/porta):

```java
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers
class OrderFlowIT {

    @Container
    @ServiceConnection
    static MongoDBContainer mongoDBContainer = new MongoDBContainer("mongo:8");

    @Container
    @ServiceConnection
    static KafkaContainer kafkaContainer = new KafkaContainer("apache/kafka:4.2.2");
}
```

### Regras Obrigatórias na Integração Backend
1. **Sem ZooKeeper:** utilize `org.testcontainers.kafka.KafkaContainer` com imagem `apache/kafka:4.2.2` (modo KRaft nativo).
2. **Compartilhamento opcional de containers:** em suítes maiores, considere uma classe base abstrata com containers `static` compartilhados (`@ServiceConnection`) para acelerar o `./mvnw verify`.
3. **Asserções assíncronas com Awaitility (proibido `Thread.sleep`):**
   ```java
   Awaitility.await()
       .atMost(Duration.ofSeconds(10))
       .pollInterval(Duration.ofMillis(200))
       .untilAsserted(() -> {
           var persisted = orderRepository.findById(orderId);
           assertThat(persisted).isPresent();
           assertThat(persisted.get().getStatus()).isEqualTo("PROCESSED");
       });
   ```
4. **Cobertura mínima de integração:**
   - Persistência MongoDB + verificação de índices únicos/constraints.
   - Serialização/desserialização real com Jackson 3 (`ProblemDetail`, datas `Instant`, `BigDecimal`).
   - Fluxo Kafka Producer -> Consumer + teste de **idempotência** (mesmo `eventId` enviado duas vezes) + encaminhamento para **DLT** em payload inválido.
   - Convenção de nomes: `*IT.java` executados pelo `maven-failsafe-plugin` na fase `./mvnw verify`.

---

## 2. Fullstack / Frontend: Testes E2E com Playwright

Localização recomendada em `Produtos/<slug>/apps/frontend/e2e/` com `playwright.config.ts`.

### Boas Práticas Playwright
1. **Page Object Model enxuto:** encapsule interações repetitivas de tela em classes/objetos de página em `e2e/pages/`.
2. **Seletores acessíveis em primeiro lugar:** use `page.getByRole(...)`, `page.getByLabel(...)`, `page.getByText(...)`; evite seletores frágeis de CSS/XPath.
3. **Sem waits fixos (`waitForTimeout`):** confie nas *web-first assertions* (`await expect(locator).toBeVisible()`, `await expect(page).toHaveURL(...)`).
4. **Isolamento de dados:** cada teste E2E deve criar seus próprios dados via UI ou chamada setup de API, sem depender da ordem de outro teste.
5. **Cenários obrigatórios:** jornada principal da história (`CT-01`), exibição de erro de regra de negócio (`ProblemDetail`) na UI e comportamento após reload (persistência real).
