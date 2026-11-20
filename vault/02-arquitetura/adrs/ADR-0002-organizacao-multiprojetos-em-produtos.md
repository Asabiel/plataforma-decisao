---
id: ADR-0002
tipo: adr
camada: 02-arquitetura
status: aceita
data: 2026-11-20
atualizado_em: 2026-11-20
decisores: [Usuário, Agente Arquiteto]
tags: [adr, multiprojeto, produtos, organizacao, isolamento]
---

# ADR-0002 — Organização Multiprojetos na Pasta `Produtos/`

## Contexto e Declaração do Problema
O repositório foi estruturado para exercitar continuamente o desenvolvimento de software com IA. Com a estrutura inicial única (`apps/` na raiz + histórias e regras diretamente em `vault/`), criar múltiplos projetos ou exercícios misturaria regras de negócio, histórias e código de domínios diferentes no mesmo espaço.

Antes de iniciar o primeiro desenvolvimento, estabeleceu-se que cada novo projeto deve residir em uma pasta própria dentro de `Produtos/` na raiz do repositório.

---

## Fatores de Decisão
- **Isolamento de contexto e código por produto:** evitar contaminação de regras, histórias e dependências entre projetos distintos.
- **Reaproveitamento das habilidades e padrões globais:** não duplicar `vault/` nem `.agents/skills/` para cada novo projeto.
- **Simplicidade operacional local:** continuar subindo um único ambiente Docker local de apoio sem conflitos de dados entre projetos.

---

## Opções Consideradas
1. **Repositório mono-projeto na raiz (`apps/` + `vault/`)** — Rejeitada por não isolar múltiplos projetos de estudo/exercício.
2. **Duplicar `vault/` e `.agents/` dentro de cada pasta de projeto** — Rejeitada por gerar fragmentação e duplicação de regras de engenharia e skills.
3. **Cofre Global (`vault/`, `.agents/skills/`, `infra/local/`) + Projetos Isolados em `Produtos/<slug-do-projeto>/`** — Escolhida.

---

## Decisão Tomada
1. Todo novo projeto criado neste repositório deve ser alocado em `Produtos/<slug-do-projeto>/` (nome em `kebab-case` sem acentos), a partir do blueprint `Produtos/_template-projeto/`, e catalogado em [Produtos/README.md](../../../Produtos/README.md).
2. Cada projeto possui internamente seus próprios `README.md`, `CHANGELOG.md`, `contexto/` (visão, personas, regras `RN-XXX`, glossário de domínio, épicos e ADRs locais), `historias/` (`backlog/`, `refinadas/`, `em-desenvolvimento/`, `concluidas/`), `docs/` e `apps/` (`backend/` e `frontend/`).
3. `vault/` permanece como **Cofre Global** de padrões de engenharia, contratos-guia, qualidade, templates canônicos (`_template-*.md`) e runbooks operacionais.
4. `infra/local/` permanece como infraestrutura Docker Compose local compartilhada (MongoDB 8, Kafka 4.2 KRaft, Kafbat UI, Mongo Express), isolando cada projeto por nome de banco MongoDB (`<slug>_db`) e prefixo de tópicos Kafka (`<slug>.<entidade>.<evento>.v1`).

---

## Consequências

### Positivas
- Cada exercício ou produto nasce limpo, autocontido e fácil de navegar.
- Habilidades em `.agents/skills/` e padrões em `vault/` evoluem uma única vez e servem a todos os projetos.
- Reduz o risco de o agente carregar contexto de um projeto ao trabalhar em outro.

### Negativas / Trade-offs e Mitigações
- Exige informar ou identificar qual é o projeto alvo (`Produtos/<slug>/`) ao acionar uma habilidade. *Mitigação:* guardrail explícito no `AGENTS.md` e verificação logo no Passo 1 de todas as skills.
- Portas padrão locais (`8080` e `4200`) suportam um backend/frontend ativo por vez sem ajuste manual. *Mitigação:* documentar portas alternativas no `README.md` do projeto quando for necessário rodar dois projetos simultaneamente.

---

## Links e Referências
- [Produtos/README.md](../../../Produtos/README.md)
- [ADR-0001-cofre-contexto-e-stack.md](./ADR-0001-cofre-contexto-e-stack.md)
- [AGENTS.md](../../../AGENTS.md)
