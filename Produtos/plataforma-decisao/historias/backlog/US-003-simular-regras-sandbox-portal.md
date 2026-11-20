---
id: US-003
epico: EP-001
titulo: "Simular execução de regras no Sandbox do portal antes de publicar"
status: backlog
prioridade: alta
regras_negocio: [RN-004, RN-005, RN-009]
adrs: []
atualizado_em: 2026-11-20
tags: [historia, control-plane, sandbox, simulacao]
---

# US-003 — Simular execução de regras no Sandbox do portal antes de publicar

> **História Evolutiva em 4 Camadas:** Consulte [quality-gates.md](../../../../vault/04-qualidade/quality-gates.md) para validar DoR e DoD.

---

## Camada 1 — Visão de Negócio (`criar-historia-negocio`)

### 1.1 Contexto e Valor de Negócio
Alterar regras sem testá-las gera alto risco de erro em produção. O Sandbox permite que o Analista valide o comportamento real da Tabela de Decisão diretamente no Portal, enxergando exatamente qual linha casou e qual saída foi produzida antes de publicar.

### 1.2 Narrativa da História
- **Como** Analista de Regras de Negócio (`PER-01`)
- **Quero** informar um payload JSON de teste no Sandbox do Portal e simular a execução contra o rascunho (`DRAFT`) ou uma versão publicada do motor
- **Para que** eu tenha certeza de que as condições, prioridades e fallback funcionam como esperado antes de distribuir para os containers em produção.

### 1.3 Regras de Negócio Vinculadas
*(Registradas em [regras-negocio.md](../../contexto/regras-negocio.md))*
- `RN-004`: Avaliação `AND` intralinha e suporte a fallback.
- `RN-005`: Resolução por *Hit Policy* (`FIRST` ou `PRIORITY`).
- `RN-009`: Quando nenhuma linha casa e não há fallback, retornar `matched = false` e saída padrão sem erro.

### 1.4 Critérios de Aceite de Negócio
- `CA-01`: Na tela do motor no Portal, o analista informa valores para os campos de entrada (via formulário dinâmico ou editor JSON) e aciona "Simular".
- `CA-02`: O Portal retorna o resultado da decisão (`output`), se houve match (`matched: true/false`), o ID/descrição da linha vencedora e quais linhas foram avaliadas.
- `CA-03`: A simulação no Sandbox não gera registros de auditoria de produção nem altera nenhuma versão ativa nos containers isolados.

### 1.5 Escopo, Fora de Escopo e Dependências
- **Inclui:** Núcleo de avaliação de Tabela de Decisão em domínio puro + endpoint de simulação no Control Plane + painel Sandbox no Angular.
- **Não inclui (fora de escopo desta fatia):** Execução em lote (batch CSV) e testes automatizados salvos no portal.
- **Dependências:** `US-002` (rascunho de tabela de decisão).

---

## Camada 2 — Refinamento Técnico / Engenharia de Software (`refinar-historia-tecnica`)
*(Pendente)*

---

## Camada 3 — Qualidade e Casos de Teste BDD (`garantir-qualidade`)
*(Pendente)*

---

## Camada 4 — Registro de Entrega e Sincronização (`escrever-documentacao`)
*(Pendente)*
