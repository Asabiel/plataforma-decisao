---
id: US-002
epico: EP-001
titulo: "Criar e editar tabela de decisão em rascunho com condições JSON e Hit Policy"
status: backlog
prioridade: alta
regras_negocio: [RN-003, RN-004, RN-005]
adrs: []
atualizado_em: 2026-11-20
tags: [historia, control-plane, tabela-decisao, dmn]
---

# US-002 — Criar e editar tabela de decisão em rascunho com condições JSON e Hit Policy

> **História Evolutiva em 4 Camadas:** Consulte [quality-gates.md](../../../../vault/04-qualidade/quality-gates.md) para validar DoR e DoD.

---

## Camada 1 — Visão de Negócio (`criar-historia-negocio`)

### 1.1 Contexto e Valor de Negócio
Com o motor cadastrado, o Analista de Regras precisa de uma interface e estrutura clara para escrever a lógica de decisão sem programar. O formato inicial escolhido é a **Tabela de Decisão** (estilo DMN simplificado com condições estruturadas em JSON), permitindo evoluir regras em modo **rascunho (`DRAFT`)** sem afetar o ambiente em execução.

### 1.2 Narrativa da História
- **Como** Analista de Regras de Negócio (`PER-01`)
- **Quero** criar e editar um rascunho de Tabela de Decisão vinculado a um motor, definindo linhas com condições, prioridades, saídas e *Hit Policy*
- **Para que** eu possa modelar decisões complexas de forma visual, ordenada e segura antes de testá-las e publicá-las.

### 1.3 Regras de Negócio Vinculadas
*(Registradas em [regras-negocio.md](../../contexto/regras-negocio.md))*
- `RN-003`: Toda versão em edição (`DRAFT`) pertence a um único motor e deve referenciar apenas campos declarados no contrato daquele motor.
- `RN-004`: Todas as condições dentro de uma mesma linha são combinadas com `AND`; linha sem condições atua como regra padrão (*fallback*).
- `RN-005`: Múltiplas linhas satisfeitas são resolvidas conforme a *Hit Policy* (`FIRST` ou `PRIORITY`).

### 1.4 Critérios de Aceite de Negócio
- `CA-01`: O analista consegue selecionar um motor cadastrado e criar/editar seu rascunho (`DRAFT`) escolhendo a `hitPolicy` (`FIRST` ou `PRIORITY`) e uma saída padrão caso nenhuma regra case.
- `CA-02`: Cada linha da tabela permite adicionar/remover condições sobre campos de entrada do contrato usando operadores (`EQUALS`, `NOT_EQUALS`, `GREATER_THAN`, `GREATER_OR_EQUAL`, `LESS_THAN`, `LESS_OR_EQUAL`, `IN`, `CONTAINS`), definir prioridade numérica, descrição e os valores de saída esperados.
- `CA-03`: O sistema impede salvar condições ou saídas que referenciem campos inexistentes no contrato do motor (`RN-003`).
- `CA-04`: O analista consegue reordenar linhas da tabela (essencial quando `hitPolicy = FIRST`) e persistir o rascunho no Portal.

### 1.5 Escopo, Fora de Escopo e Dependências
- **Inclui:** CRUD de rascunho (`DRAFT`) de Tabela de Decisão no Control Plane (API + Editor Visual Angular).
- **Não inclui (fora de escopo desta fatia):** Execução/simulação das regras (`US-003`), publicação (`US-004`) e outros formatos como CEL ou Python.
- **Dependências:** `US-001` (motor e contrato cadastrados).

---

## Camada 2 — Refinamento Técnico / Engenharia de Software (`refinar-historia-tecnica`)
*(Pendente)*

---

## Camada 3 — Qualidade e Casos de Teste BDD (`garantir-qualidade`)
*(Pendente)*

---

## Camada 4 — Registro de Entrega e Sincronização (`escrever-documentacao`)
*(Pendente)*
