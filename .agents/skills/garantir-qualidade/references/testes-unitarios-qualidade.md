# Testes Unitários de Alta Qualidade (Java 25 & Angular 22+)

Um teste unitário só agrega confiança real se falhar quando uma regra de negócio quebrar e permanecer verde durante refatorações legítimas.

---

## 1. Princípios FIRST + AAA

- **Fast:** milissegundos; zero banco real, Docker, rede ou sleeps.
- **Independent / Isolated:** qualquer teste pode rodar sozinho ou em ordem aleatória sem compartilhar estado mutável.
- **Repeatable:** determinístico (`Clock` injetado para datas/horas, UUIDs/geradores previsíveis via interface/supplier).
- **Self-Validating:** assertiva clara de sucesso/falha sem inspeção manual de logs.
- **Timely:** escrito junto com a feature (e alinhado aos `CT-XX` da história).
- **Estrutura AAA explícita:** `Arrange` (preparação), `Act` (ação única testada), `Assert` (verificação clara do resultado/estado/efeito).

---

## 2. Anti-Padrões Expressamente Proibidos

1. **Testes tautológicos / espelho:** copiar a fórmula do código de produção para o valor esperado do teste.
2. **Over-mocking:** mockar Value Objects, Records ou entidades de domínio simples em vez de instanciar objetos reais. Só mocke portas de saída externas (`RepositoryPort`, `EventPublisherPort`, `HttpClient`).
3. **Asserções fracas ou ausentes:** `assertNotNull(result)` sem verificar campos/valores importantes; ou só `verify(repo).save(any())` sem `ArgumentCaptor`/assertiva do objeto salvo.
4. **Acoplamento à implementação interna:** `verifyNoMoreInteractions` excessivo em refatorações ou verificar ordem de chamadas privadas irrelevantes ao comportamento.
5. **Testes que engolem exceções:** `try/catch` manual sem `assertThatThrownBy(...)` / `expect(() => ...).toThrow(...)`.
6. **Uso de `Thread.sleep`:** proibido em qualquer teste.

---

## 3. Padrões Recomendados por Stack

### Backend — Java 25 + JUnit 6 + AssertJ + Mockito
- Use `@DisplayName("CT-XX: Deve ...")` ou `@Nested` por caso de uso/regra.
- Use `@ParameterizedTest` com `@ValueSource` / `@CsvSource` / `@MethodSource` para cobrir partições de equivalência e fronteiras numéricas (`0`, `-0.01`, limites).
- Prefira **AssertJ**:
  - `assertThat(order.total()).isEqualByComparingTo("199.90");`
  - `assertThatThrownBy(() -> order.cancel()).isInstanceOf(OrderCannotBeCancelledException.class).hasMessageContaining("RN-004");`
- Injete `java.time.Clock` em entidades/serviços de domínio que dependem do tempo atual e use `Clock.fixed(...)` nos testes.

### Frontend — Angular 22+ + Vitest
- Teste **Stores / Services** com `TestBed.configureTestingModule({ providers: [provideZonelessChangeDetection(), provideHttpClient(), provideHttpClientTesting()] })` e `HttpTestingController`.
- Teste **Componentes Standalone** validando entrada (`fixture.componentRef.setInput(...)`), renderização dos estados `loading`/`empty`/`error`/`success` após `await fixture.whenStable()`, e emissão de `output()` ao interagir com botões/formulários.
- Verifique mensagens de validação e atributos de acessibilidade (`aria-invalid`, textos de erro) no DOM renderizado.
