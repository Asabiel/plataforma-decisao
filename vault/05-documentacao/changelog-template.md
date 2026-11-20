---
tipo: documentacao
camada: 05-documentacao
status: ativo
atualizado_em: 2026-11-20
tags: [changelog, keep-a-changelog, semver]
---

# Guia de Preenchimento do CHANGELOG

O arquivo [CHANGELOG.md](../../CHANGELOG.md) segue o padrão **Keep a Changelog 1.1.0** e **Semantic Versioning**.

---

## Categorias Permitidas

- `Added`: novas funcionalidades, histórias entregues, endpoints, eventos ou habilidades.
- `Changed`: alterações em funcionalidades existentes, regras ou configurações.
- `Deprecated`: recursos mantidos temporariamente que serão removidos no futuro.
- `Removed`: recursos ou configurações removidos.
- `Fixed`: correções de bugs.
- `Security`: correções de vulnerabilidades ou reforços de segurança.

---

## Exemplo de Entrada

```markdown
## [Unreleased]

### Added
- **US-001:** Criação do endpoint `POST /api/v1/orders`, persistência em MongoDB, evento `orders.order.created.v1` no Kafka e tela inicial no Angular.

### Fixed
- Corrigida validação de valor mínimo negativo conforme `RN-002`.
```
