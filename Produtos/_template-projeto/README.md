# `<Nome do Projeto>` (`Produtos/<slug-do-projeto>/`)

> **Instrução de uso:** Após copiar `Produtos/_template-projeto/` para `Produtos/<slug-do-projeto>/`, substitua os placeholders `<...>` pelos dados reais do projeto e registre a entrada em [Produtos/README.md](../README.md).

---

## Visão Geral e Configuração de Isolamento

- **Slug do Projeto:** `<slug-do-projeto>`
- **Banco MongoDB (na infra compartilhada):** `<slug_em_snake_case>_db`
- **Prefixo de Tópicos Kafka:** `<slug-do-projeto>.<entidade>.<evento>.v1`
- **Porta Backend / Frontend (local):** `8080` / `4200`

---

## Navegação do Projeto

- **Contexto de Negócio:** [visao-produto.md](./contexto/visao-produto.md), [personas.md](./contexto/personas.md), [regras-negocio.md](./contexto/regras-negocio.md), [glossario-dominio.md](./contexto/glossario-dominio.md)
- **Histórias:** `historias/backlog/`, `historias/refinadas/`, `historias/em-desenvolvimento/`, `historias/concluidas/`
- **Aplicações:** [apps/backend/](./apps/backend/README.md) e [apps/frontend/](./apps/frontend/README.md)
- **Changelog do Produto:** [CHANGELOG.md](./CHANGELOG.md)

---

## Padrões Globais de Engenharia

Este projeto segue integralmente o Cofre Global e o fluxo SDLC assistido por IA:
- [MOC.md](../../vault/00-indice/MOC.md)
- [fluxo-sdlc-ia.md](../../vault/00-indice/fluxo-sdlc-ia.md)
- [Infraestrutura Local Compartilhada](../../infra/local/docker-compose.yml)
