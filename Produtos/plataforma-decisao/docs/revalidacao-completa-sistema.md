# Revalidação Completa do Sistema (`EP-001` a `EP-009`)

Este documento descreve a capacidade reutilizável de revalidação ponta a ponta de todos os recursos da **Plataforma Interna de Decisão** (`US-001` a `US-030` / `RN-001` a `RN-031`).

## Execução

```powershell
# Modo rápido full-system live (exige JARs gerados em apps/backend/*/target)
powershell -NoProfile -ExecutionPolicy Bypass -File Produtos\plataforma-decisao\e2e-suite\executar-revalidacao-completa.ps1

# Modo completo (inclui mvnw verify + Vitest + ng build + Playwright mock)
powershell -NoProfile -ExecutionPolicy Bypass -File Produtos\plataforma-decisao\e2e-suite\executar-revalidacao-completa.ps1 -IncluirRegressaoCompleta
```

## Artefatos
- Orquestrador: [executar-revalidacao-completa.ps1](../e2e-suite/executar-revalidacao-completa.ps1)
- Config Playwright: [playwright.revalidacao.config.ts](../apps/frontend/playwright.revalidacao.config.ts)
- Spec 12 fases: [revalidacao-completa-plataforma.spec.ts](../apps/frontend/e2e-suite/revalidacao-completa-plataforma.spec.ts)
- Skill reutilizável: [.agents/skills/revalidar-plataforma-decisao/SKILL.md](../../../.agents/skills/revalidar-plataforma-decisao/SKILL.md)
- Evidências (ignoradas no Git): `Produtos/plataforma-decisao/evidencias-revalidacao/<timestamp>/relatorio-revalidacao.md`
