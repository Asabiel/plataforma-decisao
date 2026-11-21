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
│   ├── pages/                      # Page Objects (POM): engines.page.ts, rules-editor.page.ts, sandbox.page.ts
│   ├── support/                    # Mock stateful (/api/v1/engines, /draft e /simulate; desativado com E2E_LIVE_BACKEND=true)
│   ├── engines.spec.ts             # US-001: Fluxos CT-01->CT-02->CT-03->CT-12 e CT-11 (409 RN-001)
│   ├── rules.spec.ts               # US-002: Tabela de Decisão em rascunho (v0/v1, filtro FieldType, erro 422)
│   └── sandbox.spec.ts             # US-003: Simulação Sandbox read-only (Form <-> JSON, trace, fallback, RN-009, 404)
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
            ├── rules/              # US-002: Editor de Tabela de Decisão em rascunho (/engines/:engineKey/rules)
            │   ├── models/         # rule-draft.model.ts (HitPolicy, ConditionOperator por FieldType, parse/format)
            │   ├── data/           # RulesDraftApiService + RuleDraftStore (Signals)
            │   ├── ui/             # HitPolicySelectorComponent
            │   └── pages/          # DecisionTableEditorPageComponent
            └── sandbox/            # US-003: Sandbox de simulação (/engines/:engineKey/sandbox)
                ├── models/         # sandbox.model.ts (serialização Form/JSON e tipos de trace)
                ├── data/           # SandboxApiService + SandboxStore (Signals)
                ├── ui/             # SimulationResultPanelComponent
                └── pages/          # SandboxPageComponent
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

## Qualidade Validada (Fase 5 — `US-001`, `US-002` e `US-003`)

- **Testes Unitários (`npm.cmd test`):** `23` arquivos / `62` testes Vitest passando (`0` falhas, `0` skips).
- **Testes de Mutação (`npm.cmd run test:mutation`):** **82,99%** *mutation score* geral (`888` mortos, `167` sobreviventes, `15` sem cobertura; mínimo exigido: `>= 75%`), com **80,28%** em `features/rules/` e **75,36%** em `features/sandbox/` (`sandbox-api.service.ts` `100%`, `sandbox.model.ts` `94,55%`, `sandbox.store.ts` `90,20%`, `simulation-result-panel.component.ts` `63,64%`, `sandbox.page.ts` `56,52%`).
- **Testes E2E (`npm.cmd run test:e2e`):** `6/6` fluxos em Chromium passando (`0` falhas, `0` skips) tanto com mock *stateful* (`11.2s`) quanto contra o Control Plane real (`$env:E2E_LIVE_BACKEND='true'` + MongoDB 8, `10.6s`):
  - `engines.spec.ts` (`2/2`): `CT-01 -> CT-02 -> CT-03 -> CT-12` (persistência após `page.reload()` e `engineKey` `readonly`) e `CT-11` (`409 RN-001` preservando formulário).
  - `rules.spec.ts` (`2/2`): estado vazio (`404 DRAFT_NOT_FOUND`), filtro de operadores por `FieldType`, reordenação acessível (`Mover regra 2 para cima`), persistência `v0 -> v1` após `page.reload()` e preservação das regras editadas diante de `422 INVALID_RULE_DEFINITION`.
  - `sandbox.spec.ts` (`2/2`): formulário dinâmico sincronizado com aba Editor JSON, avaliação com precisão `BigDecimal`, fallback, saída padrão (`RN-009`) sem match e erro `404 SNAPSHOT_NOT_FOUND`.
- **Build de Produção (`npm.cmd run build`):** concluído com `0` erros.
