---
tipo: estado-sessao
camada: contexto-projeto
status: ativo
atualizado_em: 2026-12-24
---

# Estado da Sessão — Plataforma Interna de Decisão

- **Épicos concluídos:** `EP-001`, `EP-002`, `EP-003`, `EP-004`, `EP-005` e **`EP-006` (Onda 1: `US-018` a `US-021`)**.
- **Histórias concluídas:** `US-001` a `US-021` em `historias/concluidas/`.
- **Regras ativas:** `RN-001` a `RN-022`.
- **ADRs aceitas:** `ADR-0001` a `ADR-0005`.
- **Backlog refinado (próximas ondas):**
  - `EP-007` (Onda 2): `US-022`, `US-023`, `US-024`
  - `EP-008` (Onda 3): `US-025`, `US-026`, `US-027`
  - `EP-009` (Onda 4): `US-028`, `US-029`, `US-030`
- **Ambiente local:** parado e portas liberadas após smoke live e `docker compose down` (sem `-v`).
- **Git:** alterações da Onda 1 permanecem no working tree (nenhum `git commit`/`git push` solicitado).
- **Últimas evidências verificadas (`EP-006`):**
  - Pureza hexagonal: `HEXAGONAL_PURITY_OK` (`0` violações)
  - Maven `verify`: `426/426` (`75` `decision-core`, `237+21 IT` `control-plane`, `46+1 IT` `engine-runtime`, `45+1 IT` `kie-engine-runtime`)
  - PITest: `decision-core` `81%` (`511/629`), `control-plane` `82%` (`869/1065`, linha `98%`)
  - Frontend: Vitest `67/67` arquivos / `164/164` testes, `ng build` Initial `300.53 kB` (`82.52 kB` gzip), StrykerJS focado `77.33%`, Playwright E2E `16/16`
  - Smoke live `control-plane`: `/actuator/health` `UP` (`kieDmn 10.2.0`, `mongo`), `/api/v1/auth/config`, `/api/v1/auth/me`, `/api/v1/change-requests`
