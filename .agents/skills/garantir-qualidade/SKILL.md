---
name: garantir-qualidade
description: >-
  Atua como hub modular de Engenharia de Qualidade cobrindo: (1) escrita de casos de teste BDD
  em Gherkin nas histórias, (2) criação e auditoria de testes unitários de alta qualidade em Java e Angular,
  (3) configuração e execução de testes de mutação com PITest e StrykerJS, e (4) automação de testes
  de integração e E2E com Testcontainers e Playwright. Use para qualquer atividade de QA, testes ou quality gates.
---

# Garantir a Qualidade (QA Hub Modular)

Esta habilidade opera por **Progressive Disclosure** em **4 Modos Independentes**. Carregue **apenas** a referência do modo solicitado na tarefa atual (ou múltiplas em sequência caso o usuário peça validação completa).

---

## Contexto Base do Cofre (Carregar Sempre)

1. A história alvo em `Produtos/<slug>/historias/`.
2. [estrategia-testes.md](../../../vault/04-qualidade/estrategia-testes.md)
3. [quality-gates.md](../../../vault/04-qualidade/quality-gates.md)
4. [matriz-ferramentas-qa.md](../../../vault/04-qualidade/matriz-ferramentas-qa.md)

---

## Seleção de Modo Operacional

### Modo 1 — Casos de Teste nas Histórias (BDD / Gherkin)
- **Quando usar:** história já tem Camadas 1 e 2 e precisa da Camada 3 antes de ir para `refinadas/` (DoR).
- **Carregue:** [casos-teste-historias-bdd.md](./references/casos-teste-historias-bdd.md), `Produtos/<slug>/contexto/regras-negocio.md` e [_template-regras-negocio.md](../../../vault/01-produto/_template-regras-negocio.md).
- **Ação:** escreva cenários Gherkin em PT-BR (`CT-01`, `CT-02`...) cobrindo fluxo feliz, regras de negócio, limites, negativos e resiliência/DLT; preencha a matriz `RN <-> CA <-> CT <-> Camada de Teste`; se todos os critérios de DoR estiverem completos, oriente mover a história para `Produtos/<slug>/historias/refinadas/`.

### Modo 2 — Testes Unitários de Qualidade (Java 25 & Angular 22+)
- **Quando usar:** criar, revisar ou fortalecer testes unitários (`JUnit 6 + AssertJ + Mockito` ou `Vitest + TestBed/Testing Library`).
- **Carregue:** [testes-unitarios-qualidade.md](./references/testes-unitarios-qualidade.md).
- **Ação:** aplique FIRST + AAA; elimine anti-padrões (over-mocking, asserções fracas, testes tautológicos); garanta testes comportamentais cobrindo invariantes, bordas e exceções semânticas.

### Modo 3 — Testes de Mutação (PITest & StrykerJS)
- **Quando usar:** configurar, executar ou melhorar o *Mutation Score* no backend (Java 25 / PITest `1.30+`) ou frontend (Angular / Vitest / StrykerJS).
- **Carregue:** [testes-mutacao-pitest-stryker.md](./references/testes-mutacao-pitest-stryker.md).
- **Ação:** configure o plugin/runner sem excluir classes de domínio/aplicação; execute a mutação; analise mutantes `SURVIVED` e `NO_COVERAGE`; fortaleça os testes unitários até atingir os limiares do [quality-gates.md](../../../vault/04-qualidade/quality-gates.md).

### Modo 4 — Automação de Testes (Integração & E2E)
- **Quando usar:** implementar testes de integração reais (`Testcontainers` MongoDB 8 + Kafka 4 KRaft + `Awaitility`) ou E2E (`Playwright`).
- **Carregue:** [automacao-testes-integracao-e2e.md](./references/automacao-testes-integracao-e2e.md).
- **Ação:** crie `*IT.java` usando `@ServiceConnection` e sem `Thread.sleep`; valide índices MongoDB, serialização Jackson 3, retry/DLT Kafka e idempotência; crie specs Playwright com seletores acessíveis para fluxos críticos.

---

## Fechamento Obrigatório (Quality Gate)

Antes de aprovar a qualidade de qualquer entrega, execute o checklist [checklist-qa-gate.md](./resources/checklist-qa-gate.md) e registre os comandos e resultados reais na Camada 4 da história (ou encaminhe para `escrever-documentacao`).

---

## Critérios de Validação

- Todos os `CA-XX` e `RN-XXX` da história mapeados a `CT-XX` e testes automatizados reais.
- Suítes unitária e de integração executadas após a última edição sem testes ignorados.
- Limiares de mutação (`>= 80%` backend `domain`/`application`, `>= 75%` frontend) verificados por execução real.
