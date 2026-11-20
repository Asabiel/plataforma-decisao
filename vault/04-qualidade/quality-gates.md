---
tipo: qualidade
camada: 04-qualidade
status: ativo
atualizado_em: 2026-11-20
tags: [quality-gates, dor, dod, mutacao, pitest, stryker]
---

# Quality Gates — DoR, DoD e Limiares Numéricos

Estes portões de qualidade regulam a passagem das histórias entre as fases do SDLC descrito em [fluxo-sdlc-ia.md](../00-indice/fluxo-sdlc-ia.md).

---

## 1. Definition of Ready (DoR) — Antes de Iniciar Código

Uma história em `Produtos/<projeto>/historias/backlog/` só pode avançar para `refinadas/` e ser desenvolvida quando:

- [ ] **Camada 1 (Negócio):** narrativa clara, valor definido, critérios de aceite (`CA-XX`) testáveis e regras vinculadas (`RN-XXX`) registradas em `Produtos/<projeto>/contexto/regras-negocio.md` (padrão [_template-regras-negocio.md](../01-produto/_template-regras-negocio.md)).
- [ ] **Camada 2 (Técnica):** contratos REST/Kafka, modelagem/índices MongoDB, impactos Angular, RNFs e tarefas técnicas preenchidos (e eventual ADR criada).
- [ ] **Camada 3 (BDD):** cenários Gherkin (`CT-XX`) cobrindo fluxo feliz, regras de negócio, valores limite e cenários negativos/resiliência, com matriz de rastreabilidade preenchida.
- [ ] História fatiada de forma que possa ser entregue e verificada de ponta a ponta sem dependências bloqueantes abertas.

---

## 2. Definition of Done (DoD) — Antes de Concluir a História

Uma história em `Produtos/<projeto>/historias/em-desenvolvimento/` só pode ser movida para `concluidas/` quando:

- [ ] Todos os critérios de aceite (`CA-XX`) e cenários BDD (`CT-XX`) possuem implementação e cobertura automatizada.
- [ ] Suíte de testes unitários e de integração **100% verde**, sem testes `@Disabled` / `skip` órfãos.
- [ ] Limiares de testes de mutação atingidos e mutantes sobreviventes críticos tratados.
- [ ] Build de produção backend (`./mvnw verify`) e frontend (`npm run build`) passando sem erros.
- [ ] Execução local validada (containers saudáveis, backend e frontend respondendo conforme `rodar-projeto-local`).
- [ ] Camada 4 da história preenchida, `CHANGELOG.md` e arquivos afetados do Cofre sincronizados (`escrever-documentacao`).

---

## 3. Limiares Numéricos de Qualidade

| Indicador | Escopo | Meta / Limiar | Política de Exceção |
| :--- | :--- | :--- | :--- |
| **Testes Unitários (Backend & Frontend)** | Todo código novo/alterado | **100% passando** | Falhas ou `skip` bloqueiam DoD |
| **Mutation Score — PITest (Java 25)** | Pacotes `domain` e `application` | **>= 80%** *(alvo recomendado: >= 85%)* | Nunca excluir classes de domínio/aplicação para inflar score |
| **Mutation Score — StrykerJS (Angular)** | `src/app/features/**` e `core/` lógica/stores | **>= 75%** *(alvo recomendado: >= 80%)* | Nunca ignorar regras de negócio ou stores; justificar apenas mutantes equivalentes |
| **Testes de Integração (Testcontainers)** | Repositories MongoDB, Listeners/Producers Kafka, Controllers | **100% passando** | Obrigatório quando a história toca persistência ou mensageria |
| **Testes E2E (Playwright)** | Fluxos críticos ponta a ponta afetados | **100% passando** | Obrigatório para novas jornadas de usuário |
