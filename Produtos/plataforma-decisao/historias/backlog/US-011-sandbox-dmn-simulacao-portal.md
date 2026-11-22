---
id: US-011
epico: EP-003
titulo: "Implementar Sandbox DMN read-only na área exclusiva do Portal"
status: backlog
prioridade: alta
regras_negocio: [RN-013, RN-014]
adrs: [ADR-0001, ADR-0002]
atualizado_em: 2026-11-21
tags: [historia, apache-kie, dmn, sandbox, simulacao, feel, drd, ep-003]
---

# US-011 — Implementar Sandbox DMN read-only na área exclusiva do Portal

> **História Evolutiva em 4 Camadas:** Consulte [quality-gates.md](../../../../vault/04-qualidade/quality-gates.md) para validar DoR e DoD.

---

## Camada 1 — Visão de Negócio (`criar-historia-negocio`)

### 1.1 Contexto e Valor de Negócio
Modelos DMN frequentemente combinam várias decisões em grafo (**DRD**), tabelas com política `COLLECT SUM` e expressões **FEEL** sobre faixas e listas. Antes de publicar um rascunho `.dmn` para os containers isolados de produção, o Analista de Regras (`PER-01`) precisa simular cenários diretamente no **Sandbox DMN** do Portal, inspecionando não apenas a decisão final, mas também as **decisões intermediárias do DRD** e eventuais mensagens de erro FEEL.

A avaliação no Sandbox deve executar exatamente a mesma engine DMN (`kie-dmn-core`) que será usada em produção, garantindo paridade completa entre o teste no Portal e a execução distribuída.

### 1.2 Narrativa da História
- **Como** Analista de Regras de Negócio (`PER-01`)
- **Quero** simular payloads JSON contra o rascunho (`DRAFT`) ou versão publicada (`PUBLISHED`) de um motor DMN na área exclusiva do Portal
- **Para que** eu possa validar todas as decisões intermediárias e finais do diagrama antes de publicar, identificando falhas de expressão FEEL ou dados ausentes em ambiente seguro *read-only*.

### 1.3 Regras de Negócio Vinculadas
*(Todas registradas em [regras-negocio.md](../../contexto/regras-negocio.md))*
- `RN-013` *(proposta)*: Fluxo de simulação restrito à área exclusiva DMN.
- `RN-014` *(proposta)*: Execução segura sobre modelo `.dmn` válido respeitando proteção contra conteúdo malicioso/inválido.

### 1.4 Critérios de Aceite de Negócio
- `CA-01` **Execução stateless e *read-only*:** A simulação no Sandbox avalia o modelo `.dmn` em memória sem modificar o rascunho salvo, sem criar publicações e sem emitir eventos para o broker.
- `CA-02` **Suporte a `DRAFT` e `PUBLISHED`:** Por padrão simula contra o rascunho (`DRAFT`), permitindo alternar para uma versão `PUBLISHED` específica assim que o versionamento estiver disponível (`US-012`), retornando erro controlado (`404`) quando o alvo não existir.
- `CA-03` **Visibilidade de decisões do DRD e alertas FEEL:** O retorno e o painel visual no Portal exibem claramente o resultado de cada nó de decisão avaliado no DRD (nome da decisão, status de avaliação, valor resultante), a saída consolidada, eventuais mensagens de diagnóstico/FEEL retornadas pelo motor e o tempo de avaliação em milissegundos.
- `CA-04` **Entrada flexível no Portal:** O usuário consegue preencher os dados de entrada a partir dos *Input Data* detectados no modelo DMN ou colar diretamente um JSON no editor de payload, com pré-validação de JSON inválido e aviso explícito de modo *read-only*.
- `CA-05` **Paridade determinística:** A lógica de execução do Sandbox DMN é compartilhada ou idêntica à do futuro runtime isolado KIE (`US-013`), preservando tipos numéricos, booleanos, datas/strings e listas no padrão FEEL/DMN.

### 1.5 Escopo, Fora de Escopo e Dependências
- **Inclui:**
  - Caso de uso e endpoint REST de simulação DMN *read-only* para `DRAFT` (e suporte preparado para `PUBLISHED`).
  - Tela e painel de resultado no Sandbox DMN dentro da área `/kie-engines/:engineKey/sandbox`, exibindo resultados por decisão do DRD e alertas FEEL.
- **Não inclui (fora de escopo desta fatia):**
  - Publicação imutável de versões `.dmn` (`US-012`) e execução em containers `kie-engine-runtime` (`US-013`).
- **Diretriz de Mitigação:** manter avaliação encapsulada sobre `kie-dmn-core` puro sem expor dependências KIE fora da camada de infraestrutura DMN e sem registrar dados sensíveis do payload de entrada em logs (LGPD).
- **Dependências:** `US-010` (`Editor Visual DMN e Rascunho .dmn`).

---

## Camada 2 — Refinamento Técnico / Engenharia de Software (`refinar-historia-tecnica`)
> *(A preencher na etapa de refinamento técnico via skill `refinar-historia-tecnica`)*

### 2.1 Análise de Impacto Arquitetural
*(Pendente)*

### 2.2 Contratos REST (OpenAPI)
*(Pendente)*

### 2.3 Mensageria Kafka (KRaft)
*(Pendente)*

### 2.4 Modelagem MongoDB
*(Pendente)*

### 2.5 Impacto Frontend Angular 22+
*(Pendente)*

### 2.6 Requisitos Não Funcionais (Segurança, Performance, Observabilidade)
*(Pendente)*

### 2.7 Decomposição em Tarefas Técnicas
*(Pendente)*

---

## Camada 3 — Qualidade e Casos de Teste BDD (`garantir-qualidade`)
> *(A preencher na etapa BDD / DoR via skill `garantir-qualidade`)*

### 3.1 Cenários BDD (Gherkin)
*(Pendente)*

### 3.2 Matriz de Rastreabilidade
*(Pendente)*

### 3.3 Alvos de Qualidade e Mutação
*(Pendente)*

---

## Camada 4 — Registro de Entrega e Sincronização (`escrever-documentacao`)

### 4.1 Checklist Definition of Done (DoD)
- [ ] Sandbox DMN backend e frontend implementados segundo padrões do Cofre
- [ ] Testes unitários verdes, mutação (PITest/Stryker) nos alvos e testes de integração/E2E verdes
- [ ] Documentação do projeto e contratos REST sincronizados

### 4.2 Evidências e Documentos Atualizados
- **Comandos executados / Scores:** `<registrar resultados reais após execução>`
- **Arquivos atualizados no Projeto / Cofre:** `<links>`
