# Changelog

Todas as mudanças notáveis deste repositório serão documentadas neste arquivo.

O formato é baseado em [Keep a Changelog](https://keepachangelog.com/pt-BR/1.1.0/),
e este projeto adere ao [Semantic Versioning](https://semver.org/lang/pt-BR/).

## [Unreleased]

### Added
- Estrutura inicial do Cofre de Contexto modular (`vault/`) dividido em sete camadas: índice, produto, arquitetura, histórias, qualidade, documentação e operação local.
- Roteador de contexto raiz (`AGENTS.md`), guia principal (`README.md`), `.gitignore` e `.editorconfig`.
- Sete habilidades modulares em `.agents/skills/` com Progressive Disclosure (`criar-historia-negocio`, `refinar-historia-tecnica`, `desenvolver-backend-java`, `desenvolver-frontend-angular`, `garantir-qualidade`, `escrever-documentacao` e `rodar-projeto-local`).
- Infraestrutura Docker Compose local em `infra/local/` com MongoDB 8, Apache Kafka 4.2.2 (KRaft single-node), Kafbat Kafka UI (`:8085`) e Mongo Express (`:8086`).
- Scripts PowerShell auxiliares de pré-requisitos (`check-prereqs.ps1`) e validação de saúde local (`healthcheck-local.ps1`).
- ADR fundacional `ADR-0001-cofre-contexto-e-stack.md` e ADR de arquitetura multiprojetos `ADR-0002-organizacao-multiprojetos-em-produtos.md`.
- Estrutura multiprojetos em `Produtos/` com catálogo (`Produtos/README.md`) e blueprint completo (`Produtos/_template-projeto/`).

### Changed
- Convertido `vault/` para Cofre Global com templates canônicos em `vault/01-produto/_template-*.md` e atualizado `AGENTS.md`, skills e scripts para isolar cada projeto em `Produtos/<slug-do-projeto>/` (removendo o diretório raiz `apps/`).
