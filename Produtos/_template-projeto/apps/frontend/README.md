# Frontend (`apps/frontend/`) — Angular 22+

Este diretório receberá a aplicação **Angular 22+** (Standalone Components, Signals, Zoneless, `OnPush`, `@angular/build` e Vitest) ao desenvolver as primeiras histórias técnicas deste produto usando a skill [desenvolver-frontend-angular](../../../../.agents/skills/desenvolver-frontend-angular/SKILL.md).

---

## Estrutura Feature-First Prevista

```text
apps/frontend/
├── package.json
├── angular.json
├── proxy.conf.json           # Encaminha /api -> http://localhost:8080
├── stryker.config.json       # Mutação via @stryker-mutator/vitest-runner
├── playwright.config.ts      # Testes E2E
├── e2e/
└── src/app/
    ├── core/
    ├── shared/
    └── features/
```

---

## Comandos Padrão (Após Scaffold)

- **Rodar dev server local:** `npm start`
- **Build de produção:** `npm run build`
- **Testes unitários (Vitest):** `npm test`
- **Testes de mutação (StrykerJS):** `npm run test:mutation`
- **Testes E2E (Playwright):** `npx playwright test`
