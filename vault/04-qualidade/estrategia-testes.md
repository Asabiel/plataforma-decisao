---
tipo: qualidade
camada: 04-qualidade
status: ativo
atualizado_em: 2026-11-20
tags: [qualidade, estrategia-testes, bdd, mutacao, testcontainers, playwright]
---

# Estratégia de Testes e Qualidade

Nossa estratégia combina **Shift-Left Testing** (qualidade desenhada antes do código via BDD na história) com **verificação profunda de eficácia de testes** por meio de testes de mutação (PITest e StrykerJS) e testes de integração reais (Testcontainers e Playwright).

---

## 1. Modelo de Camadas (Troféu de Testes)

```mermaid
flowchart BT
    U["1. Testes Unitários + Mutação<br/>JUnit 6 + PITest (Java) | Vitest + StrykerJS (Angular)<br/>Rápidos, isolados, focados em domínio e comportamento"] --> I["2. Testes de Integração & Contrato<br/>Testcontainers (MongoDB 8 + Kafka 4 KRaft) + Awaitility<br/>Persistência real, serialização Jackson 3, retry/DLT"]
    I --> E["3. Testes E2E Críticos<br/>Playwright (Browser real)<br/>Jornadas críticas de ponta a ponta com acessibilidade"]
    B["0. Shift-Left: BDD nas Histórias (Gherkin)<br/>Alinhamento de regras antes da primeira linha de código"] --> U
```

---

## 2. Princípios Inegociáveis

1. **Testar comportamento e invariantes, nunca detalhes internos:** evite mocks excessivos no domínio ou testes acoplados a nomes de métodos privados.
2. **Cobertura de linha não basta:** 100% de cobertura sem boas asserções deixa bugs passarem. Por isso aplicamos **testes de mutação** (PITest / StrykerJS) para medir se os testes realmente detectam defeitos injetados.
3. **Zero `Thread.sleep`:** testes assíncronos (Kafka / UI) devem usar **Awaitility** (backend) ou auto-waiting assertions do **Playwright** / Vitest.
4. **Ambiente realista na integração:** sempre teste MongoDB e Kafka KRaft com **Testcontainers** reais (via `@ServiceConnection`), evitando bancos em memória que mascaram índices, queries ou comportamento de serialização.
5. **Rastreabilidade viva:** cada regra de negócio (`RN-XXX`) deve mapear para pelo menos um cenário BDD (`CT-XX`) e um teste automatizado.
