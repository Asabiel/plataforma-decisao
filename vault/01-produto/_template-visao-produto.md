---
tipo: template
camada: 01-produto
status: template
atualizado_em: 2026-11-20
tags: [produto, visao, escopo, objetivos, template]
---

# Template Canônico — Visão do Produto

> **Instrução de uso:** Não preencha este template diretamente em `vault/`. Ao iniciar um projeto em `Produtos/<slug-do-projeto>/`, copie `Produtos/_template-projeto/` (que já inclui `contexto/visao-produto.md`) e preencha o arquivo específico do projeto.

---

## 1. Nome e Propósito do Produto
- **Nome do Produto:** `<A definir>`
- **Slug:** `<slug-do-projeto>`
- **Elevator Pitch:** Para `[público-alvo]` que `[necessidade/dor]`, o `[nome do produto]` é um(a) `[categoria]` que `[benefício principal]`, ao contrário de `[alternativa atual]`, entregando `[diferencial]`.

---

## 2. Problema a Resolver
- Qual dor real ou ineficiência motivou este projeto?
- Quais as consequências de não resolver esse problema hoje?

---

## 3. Objetivos e Métricas de Sucesso (OKRs / KPIs)

| ID | Objetivo de Negócio | Métrica / Indicador | Meta Inicial |
| :--- | :--- | :--- | :--- |
| `OBJ-01` | `<Ex: Reduzir tempo de cadastro>` | `<Ex: Tempo médio de conclusão>` | `<Ex: < 60 segundos>` |

---

## 4. Escopo Inicial (MVP) vs. Fora de Escopo

### Dentro do Escopo Inicial
- Item 1
- Item 2

### Explicitamente Fora de Escopo (Neste Momento)
- Item A (motivo / fase futura)
- Item B (motivo / fase futura)

---

## 5. Restrições e Premissas de Negócio
- **Restrições regulatórias / compliance:** (ex.: LGPD, auditoria de ações críticas, retenção de dados)
- **Premissas operacionais:** (ex.: uso via navegador desktop/mobile, processamento assíncrono tolerante a falhas via eventos)
- **Canais e integrações previstas:** (ex.: frontend Angular + API REST Spring Boot + eventos Kafka)
