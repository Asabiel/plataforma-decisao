---
id: US-001
epico: EP-001
titulo: "Cadastrar motor de decisão e definir contrato de entrada e saída"
status: backlog
prioridade: alta
regras_negocio: [RN-001, RN-002]
adrs: []
atualizado_em: 2026-11-20
tags: [historia, control-plane, motor]
---

# US-001 — Cadastrar motor de decisão e definir contrato de entrada e saída

> **História Evolutiva em 4 Camadas:** Consulte [quality-gates.md](../../../../vault/04-qualidade/quality-gates.md) para validar DoR e DoD.

---

## Camada 1 — Visão de Negócio (`criar-historia-negocio`)

### 1.1 Contexto e Valor de Negócio
Para que o Portal Único consiga governar múltiplos domínios isolados (como `elegibilidade-credito` e `alerta-fraude`), o primeiro passo é permitir o cadastro de cada motor com um identificador único (`engineKey`) e o contrato explícito dos campos que ele aceita na entrada e retorna na saída.

### 1.2 Narrativa da História
- **Como** Engenheiro de Plataforma (`PER-02`) ou Analista de Regras (`PER-01`) (em [personas.md](../../contexto/personas.md))
- **Quero** cadastrar um novo motor de decisão no Portal informando seu `engineKey`, nome, descrição e os campos tipados de entrada e saída
- **Para que** as regras desse domínio possam ser parametrizadas com segurança e cada container de execução saiba exatamente qual motor representa.

### 1.3 Regras de Negócio Vinculadas
*(Registradas em [regras-negocio.md](../../contexto/regras-negocio.md))*
- `RN-001`: Todo motor deve possuir um `engineKey` único em formato `kebab-case` (letras minúsculas, números e hífen).
- `RN-002`: Um motor deve declarar ao menos 1 campo de entrada e 1 campo de saída no seu contrato antes de publicar regras.

### 1.4 Critérios de Aceite de Negócio
- `CA-01`: O usuário consegue criar um motor informando `engineKey`, `nome`, `descrição`, campos de entrada (`nome`, `tipo`: `STRING | NUMBER | BOOLEAN | LIST`, `obrigatório`) e campos de saída (`nome`, `tipo`).
- `CA-02`: O sistema bloqueia o cadastro se o `engineKey` já existir ou não estiver no formato `kebab-case` (`RN-001`), exibindo mensagem clara ao usuário.
- `CA-03`: O Portal exibe a listagem dos motores cadastrados com `engineKey`, nome, quantidade de campos do contrato e status da última versão publicada (ou "Sem versão publicada").
- `CA-04`: É possível visualizar e editar metadados/contrato de um motor já cadastrado enquanto não houver quebra incompatível ou conforme evolução do rascunho.

### 1.5 Escopo, Fora de Escopo e Dependências
- **Inclui:** Criação, listagem e visualização/edição básica de motores e seus contratos de entrada/saída no Portal (API + UI Angular + persistência MongoDB).
- **Não inclui (fora de escopo desta fatia):** Edição da tabela de decisão (`US-002`), simulação (`US-003`), publicação (`US-004`) e execução em containers (`US-005`).
- **Dependências:** Nenhuma (primeira história fundacional do produto).

---

## Camada 2 — Refinamento Técnico / Engenharia de Software (`refinar-historia-tecnica`)
*(Pendente — acionar skill `refinar-historia-tecnica`)*

---

## Camada 3 — Qualidade e Casos de Teste BDD (`garantir-qualidade`)
*(Pendente — acionar skill `garantir-qualidade` Modo 1 após refinamento técnico)*

---

## Camada 4 — Registro de Entrega e Sincronização (`escrever-documentacao`)
*(Pendente)*
