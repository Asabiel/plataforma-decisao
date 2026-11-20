---
tipo: template
camada: 01-produto
status: template
atualizado_em: 2026-11-20
tags: [produto, personas, usuarios, template]
---

# Template Canônico — Personas e Perfis de Usuário

> **Instrução de uso:** Utilize este modelo como referência padrão. As personas concretas de cada projeto ficam em `Produtos/<slug-do-projeto>/contexto/personas.md`.

---

## Template de Persona

### `PER-01` — `<Nome / Papel da Persona>`
- **Perfil / Contexto:** Quem é esse usuário e em qual ambiente opera?
- **Objetivos principais:** O que deseja alcançar ao usar o sistema?
- **Dores atuais:** O que o frustra ou consome tempo hoje?
- **Permissões e restrições de acesso:** O que pode ver/executar e o que é restrito?
- **Jornadas principais:** Fluxos frequentes no sistema.

---

## Matriz Resumo de Perfis

| ID | Papel | Canal Principal | Ações Críticas |
| :--- | :--- | :--- | :--- |
| `PER-01` | `<Ex: Cliente Final>` | Web (Angular) | `<Ex: Criar e acompanhar solicitações>` |
| `PER-02` | `<Ex: Operador Interno>` | Web (Angular) | `<Ex: Analisar, aprovar ou rejeitar>` |
| `PER-03` | `<Ex: Sistema Integrador>` | API / Kafka | `<Ex: Publicar ou consumir eventos de domínio>` |
