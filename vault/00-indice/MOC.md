---
tipo: indice
camada: 00-indice
status: ativo
atualizado_em: 2026-11-20
tags: [moc, indice, cofre-contexto, navegacao, produtos]
---

# Map of Content (MOC) — Cofre de Contexto

Bem-vindo ao índice central do **Cofre de Contexto (Context Vault)**. Este arquivo funciona como o mapa de navegação principal tanto para humanos (em IDEs ou Obsidian) quanto para agentes de IA operando com **Progressive Disclosure**.

> **Organização Multiprojetos:** `vault/` armazena os padrões globais de engenharia, templates canônicos e decisões gerais do repositório. Todo projeto específico fica isolado em sua própria pasta dentro de [Produtos/](../../Produtos/README.md) (`Produtos/<slug-do-projeto>/`).

---

## Matriz de Contexto Mínimo por Tarefa (Economia de Tokens)

Antes de executar uma atividade, leia **apenas** os arquivos globais e os arquivos do projeto alvo (`Produtos/<projeto>/`) indicados abaixo:

| Atividade / Fase | Habilidade Acionada | Arquivos Mínimos (Projeto Alvo + Cofre Global) |
| :--- | :--- | :--- |
| **Criar História de Negócio** | [criar-historia-negocio](../../.agents/skills/criar-historia-negocio/SKILL.md) | `Produtos/<projeto>/contexto/{visao-produto.md, personas.md, regras-negocio.md, glossario-dominio.md}`, [_template-historia.md](../03-historias/_template-historia.md) |
| **Refinar História (Técnico)** | [refinar-historia-tecnica](../../.agents/skills/refinar-historia-tecnica/SKILL.md) | História alvo em `Produtos/<projeto>/historias/`, [tech-stack.md](../02-arquitetura/tech-stack.md), [padroes-arquitetura.md](../02-arquitetura/padroes-arquitetura.md), [guia-openapi-rest.md](../02-arquitetura/contratos/guia-openapi-rest.md), [guia-asyncapi-kafka.md](../02-arquitetura/contratos/guia-asyncapi-kafka.md) |
| **Casos de Teste nas Histórias (BDD)** | [garantir-qualidade](../../.agents/skills/garantir-qualidade/SKILL.md) | História alvo, `Produtos/<projeto>/contexto/regras-negocio.md`, [estrategia-testes.md](../04-qualidade/estrategia-testes.md), [quality-gates.md](../04-qualidade/quality-gates.md) |
| **Desenvolver Backend (Java 25)** | [desenvolver-backend-java](../../.agents/skills/desenvolver-backend-java/SKILL.md) | História alvo, [tech-stack.md](../02-arquitetura/tech-stack.md), [padroes-arquitetura.md](../02-arquitetura/padroes-arquitetura.md), [convencoes-codigo.md](../02-arquitetura/convencoes-codigo.md) |
| **Desenvolver Frontend (Angular 22+)** | [desenvolver-frontend-angular](../../.agents/skills/desenvolver-frontend-angular/SKILL.md) | História alvo, [tech-stack.md](../02-arquitetura/tech-stack.md), [padroes-arquitetura.md](../02-arquitetura/padroes-arquitetura.md), [convencoes-codigo.md](../02-arquitetura/convencoes-codigo.md) |
| **Testes Unitários / Mutação / Automação** | [garantir-qualidade](../../.agents/skills/garantir-qualidade/SKILL.md) | História alvo, [quality-gates.md](../04-qualidade/quality-gates.md), [matriz-ferramentas-qa.md](../04-qualidade/matriz-ferramentas-qa.md) |
| **Documentar & Sincronizar Cofre** | [escrever-documentacao](../../.agents/skills/escrever-documentacao/SKILL.md) | [padroes-documentacao.md](../05-documentacao/padroes-documentacao.md), [changelog-template.md](../05-documentacao/changelog-template.md), `Produtos/<projeto>/CHANGELOG.md`, [CHANGELOG.md](../../CHANGELOG.md) |
| **Rodar Projeto Localmente** | [rodar-projeto-local](../../.agents/skills/rodar-projeto-local/SKILL.md) | [ambiente-local.md](../06-operacao-local/ambiente-local.md), [execucao-local.md](../05-documentacao/runbooks/execucao-local.md), [troubleshooting.md](../06-operacao-local/troubleshooting.md) |

---

## Mapa Completo das 7 Camadas do Cofre Global

### 00 — Índice e Governança
- [MOC.md](./MOC.md) — Este índice central.
- [fluxo-sdlc-ia.md](./fluxo-sdlc-ia.md) — Ciclo de vida ponta a ponta, handoffs e gates entre habilidades.
- [catalogo-habilidades.md](./catalogo-habilidades.md) — Referência detalhada das 7 skills e exemplos de prompts.
- [glossario.md](./glossario.md) — Vocabulário global de engenharia (glossários de negócio ficam em cada projeto).

### 01 — Templates Canônicos de Produto
*(Cada projeto instancia e mantém seus arquivos vivos em `Produtos/<slug>/contexto/`.)*
- [_template-visao-produto.md](../01-produto/_template-visao-produto.md) — Modelo de visão de produto.
- [_template-personas.md](../01-produto/_template-personas.md) — Modelo de personas e perfis.
- [_template-regras-negocio.md](../01-produto/_template-regras-negocio.md) — Modelo de catálogo de regras (`RN-XXX`).
- [_template-epico.md](../01-produto/epicos/_template-epico.md) — Modelo de épicos (`EP-XXX`).

### 02 — Arquitetura e Padrões Técnicos
- [tech-stack.md](../02-arquitetura/tech-stack.md) — Versões oficiais e racional da stack.
- [padroes-arquitetura.md](../02-arquitetura/padroes-arquitetura.md) — Arquitetura Hexagonal no backend e Feature-First no frontend.
- [convencoes-codigo.md](../02-arquitetura/convencoes-codigo.md) — Nomenclatura, commits, logging, erros e segurança.
- [guia-openapi-rest.md](../02-arquitetura/contratos/guia-openapi-rest.md) — Padrões de APIs RESTful, `ProblemDetail` e OpenAPI 3.1.
- [guia-asyncapi-kafka.md](../02-arquitetura/contratos/guia-asyncapi-kafka.md) — Tópicos, envelope de eventos, idempotência e DLT no Kafka 4.x.
- [_template-adr.md](../02-arquitetura/adrs/_template-adr.md) — Modelo MADR para registros de decisão arquitetural.
- [ADR-0001-cofre-contexto-e-stack.md](../02-arquitetura/adrs/ADR-0001-cofre-contexto-e-stack.md) — ADR fundacional do Cofre e stack.
- [ADR-0002-organizacao-multiprojetos-em-produtos.md](../02-arquitetura/adrs/ADR-0002-organizacao-multiprojetos-em-produtos.md) — Organização multiprojetos isolados em `Produtos/`.

### 03 — Templates de Histórias
- [_template-historia.md](../03-historias/_template-historia.md) — Template evolutivo em 4 camadas (instanciado em `Produtos/<slug>/historias/`).

### 04 — Qualidade
- [estrategia-testes.md](../04-qualidade/estrategia-testes.md) — Pirâmide/troféu de testes e Shift-Left com BDD.
- [quality-gates.md](../04-qualidade/quality-gates.md) — Definition of Ready (DoR), Definition of Done (DoD) e metas de mutação.
- [matriz-ferramentas-qa.md](../04-qualidade/matriz-ferramentas-qa.md) — Ferramentas, escopos, comandos e locais de relatórios.

### 05 — Documentação
- [padroes-documentacao.md](../05-documentacao/padroes-documentacao.md) — Framework Diátaxis, diagramas C4/Mermaid e política anti-drift.
- [changelog-template.md](../05-documentacao/changelog-template.md) — Guia rápido Keep a Changelog.
- [execucao-local.md](../05-documentacao/runbooks/execucao-local.md) — Runbook passo a passo de subida e operação local.

### 06 — Operação Local
- [ambiente-local.md](../06-operacao-local/ambiente-local.md) — Pré-requisitos, mapa de portas e variáveis de ambiente.
- [troubleshooting.md](../06-operacao-local/troubleshooting.md) — Diagnóstico e solução de problemas comuns em ambiente local.

---

## Produtos, Raiz e Infraestrutura Compartilhada
- [Produtos/README.md](../../Produtos/README.md) — Catálogo de projetos e guia de isolamento por produto.
- [Produtos/\_template-projeto/](../../Produtos/_template-projeto/README.md) — Blueprint padrão para inicializar novos projetos.
- [AGENTS.md](../../AGENTS.md) — Roteador de regras para agentes.
- [README.md](../../README.md) — Visão geral do repositório.
- [docker-compose.yml](../../infra/local/docker-compose.yml) — Stack local compartilhada (MongoDB 8, Kafka 4 KRaft, Kafbat UI, Mongo Express).
