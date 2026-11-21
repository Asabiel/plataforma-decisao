# Frontend (`apps/frontend/`) — Angular 22.3.0

Aplicação web do **Portal Único (Control Plane)** da **Plataforma Interna de Decisão**, construída com **Angular 22.3.0**, **Standalone Components**, **Zoneless Change Detection**, **Signals**, `ChangeDetectionStrategy.OnPush`, **TypeScript `strict: true`** e **Vitest 5**.

---

## Estrutura Feature-First Implementada

```text
apps/frontend/
├── package.json
├── angular.json
├── proxy.conf.json                 # Encaminha /api -> http://localhost:8080
├── playwright.config.ts            # Suíte E2E Playwright (Chromium, porta 4200)
├── stryker.config.json             # Mutação via @stryker-mutator/vitest-runner
├── vitest.config.ts                # Config Vitest standalone (@analogjs/vite-plugin-angular)
├── e2e/
│   ├── pages/                      # Page Objects (POM) com seletores acessíveis
│   ├── support/                    # Mock stateful para /api/v1/engines (desativado com E2E_LIVE_BACKEND=true)
│   └── engines.spec.ts             # Fluxos CT-01->CT-02->CT-03->CT-12 e CT-11 (409 RN-001)
└── src/
    ├── index.html
    ├── styles.scss                 # Design tokens, acessibilidade WCAG AA e estilos globais
    ├── test-setup.ts               # Bootstrap JIT/TestBed para Vitest no StrykerJS
    └── app/
        ├── app.config.ts           # provideZonelessChangeDetection + provideRouter + provideHttpClient
        ├── app.routes.ts           # Lazy-loading de features
        ├── core/
        │   ├── interceptors/       # correlation-id.interceptor.ts, problem-detail.interceptor.ts
        │   ├── layout/             # LayoutShellComponent (header, nav, skip-link, main)
        │   └── models/             # ProblemDetail (RFC 9457) + normalizeHttpError()
        ├── shared/ui/
        │   └── problem-detail-alert/ # ProblemDetailAlertComponent (role="alert")
        └── features/
            ├── engines/            # US-001: Cadastro, listagem paginada, detalhe e edição
            │   ├── models/         # engine.model.ts (DTOs e validadores alinhados ao decision-core)
            │   ├── data/           # EnginesApiService + EnginesStore (Signals)
            │   ├── ui/             # EngineStatusBadge, EngineTable, ContractFieldsEditor
            │   ├── pages/          # EngineListPage, EngineDetailPage, EngineFormPage
            │   └── engines.routes.ts
            └── rules/              # US-002: Editor de Tabela de Decisão em rascunho (/engines/:engineKey/rules)
                ├── models/         # rule-draft.model.ts (HitPolicy, ConditionOperator por FieldType, parse/format)
                ├── data/           # RulesDraftApiService + RuleDraftStore (Signals)
                ├── ui/             # HitPolicySelectorComponent
                └── pages/          # DecisionTableEditorPageComponent
```

---

## Pré-Requisitos e Comandos Padrão (PowerShell)

- **Node.js:** `v22.22.3+` ou `v24.15.0+` (validado localmente com `v22.23.5`).
- No PowerShell do Windows, prefira `npm.cmd` caso a *ExecutionPolicy* restrinja `npm.ps1`.

- **Rodar dev server local (com proxy `/api` -> `:8080`):** `npm.cmd start`
- **Build de produção:** `npm.cmd run build`
- **Testes unitários (Vitest):** `npm.cmd test`
- **Testes de mutação (StrykerJS):** `npm.cmd run test:mutation` (usa `vitest.config.ts` com `@analogjs/vite-plugin-angular` e `tsconfig.json`; relatório HTML gerado em `reports/mutation/mutation.html`)
- **Instalar browser E2E (primeira execução):** `npx.cmd playwright install chromium`
- **Testes E2E (Playwright Chromium):** `npm.cmd run test:e2e` (sobe `npm.cmd start` automaticamente e usa mock stateful de `/api/v1/engines`; para executar contra backend Spring Boot real, defina `$env:E2E_LIVE_BACKEND = 'true'` no PowerShell)

---

## Qualidade Validada (Fase 5 — `US-001`)

- **Testes Unitários (`npm.cmd test`):** `13` arquivos / `40` testes Vitest passando (`0` falhas, `0` skips).
- **Testes de Mutação (`npm.cmd run test:mutation`):** **88,10%** *mutation score* (`444` mortos, `60` sobreviventes, `0` sem cobertura; mínimo exigido: `>= 75%`).
- **Testes E2E (`npm.cmd run test:e2e`):** `2` fluxos em Chromium passando (`0` falhas, `0` skips) cobrindo `CT-01 -> CT-02 -> CT-03 -> CT-12` (com persistência após `page.reload()` e `engineKey` `readonly`) e `CT-11` (`409 RN-001` preservando formulário).
- **Build de Produção (`npm.cmd run build`):** concluído com `0` erros.
