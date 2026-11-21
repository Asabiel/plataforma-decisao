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
├── playwright.e2e-suite.config.ts  # Suíte E2E integrada US-008 com gravação de vídeo e coleta de desempenho
├── stryker.config.json             # Mutação via @stryker-mutator/vitest-runner
├── vitest.config.ts                # Config Vitest standalone (@analogjs/vite-plugin-angular)
├── e2e/
│   ├── pages/                      # Page Objects (POM): engines.page.ts, rules-editor.page.ts, sandbox.page.ts, versions.page.ts
│   ├── support/                    # Mock stateful (/engines, /draft, /simulate, /publish, /versions*, /topology; desativado com E2E_LIVE_BACKEND=true)
│   ├── engines.spec.ts             # US-001: Fluxos CT-01->CT-02->CT-03->CT-12 e CT-11 (409 RN-001)
│   ├── rules.spec.ts               # US-002: Tabela de Decisão em rascunho (v0/v1, filtro FieldType, erro 422)
│   ├── sandbox.spec.ts             # US-003: Simulação Sandbox read-only (Form <-> JSON, trace, fallback, RN-009, 404)
│   ├── versions.spec.ts            # US-004: Publicação imutável, bloqueio RN-006, gaveta read-only e simulação PUBLISHED
│   └── topology.spec.ts            # US-006: Painel de topologia, filtros ONLINE/OFFLINE/DEFASADA e instâncias no detalhe do motor
├── e2e-suite/                      # US-008: Jornada E2E integrada com os 17 cenários da US-007 + vídeo + relatórios
│   ├── evidence-writer.ts          # Consolidador min/avg/p50/p95/max + geração de quadro-desempenho e resultado-execucao
│   └── us007-integrado.spec.ts     # Portal + Control Plane + Kafka + 3 runtimes (:8081/:8082/:8083) + Topologia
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
            ├── sandbox/            # US-003: Sandbox de simulação (/engines/:engineKey/sandbox)
            │   ├── models/         # sandbox.model.ts (serialização Form/JSON e tipos de trace)
            │   ├── data/           # SandboxApiService + SandboxStore (Signals)
            │   ├── ui/             # SimulationResultPanelComponent
            │   └── pages/          # SandboxPageComponent
            ├── versions/           # US-004: Publicação imutável e histórico (/engines/:engineKey/versions)
            │   ├── models/         # version.model.ts (resumo ativo/desabilitada, generateIdempotencyKey)
            │   ├── data/           # VersionsApiService + VersionsStore (Signals, Idempotency-Key)
            │   ├── ui/             # PublishVersionDialogComponent, VersionHistoryTableComponent, VersionSnapshotDrawerComponent
            │   └── pages/          # VersionsHistoryPageComponent
            └── topology/           # US-006: Topologia e heartbeat das instâncias (/topology)
                ├── models/         # topology.model.ts (ConnectivityStatus, VersionSyncStatus, InstanceTopologyView)
                ├── data/           # TopologyApiService + TopologyStore (Signals, filtros engineKey/status/syncStatus)
                ├── ui/             # InstanceStatusBadgeComponent, TopologySummaryCardsComponent, AutoRefreshControlsComponent (DestroyRef), EngineTopologyGroupCardComponent
                └── pages/          # TopologyDashboardPageComponent (rota /topology + seção em EngineDetailPageComponent)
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
- **Suíte E2E Integrada com Evidências (`US-008` / Casos `US-007`):** `npm.cmd run test:e2e:us007` (ou preferencialmente `.\Produtos\plataforma-decisao\e2e-suite\executar-e2e-us007.ps1` na raiz do repositório, com Control Plane `:8080`, Portal `:4200` e os 3 runtimes `:8081/:8082/:8083` ativos)

---

## Qualidade Validada (Fase 5 — `US-001` a `US-008`)

- **Testes Unitários (`npm.cmd test`):** `37` arquivos / `87` testes Vitest passando (`0` falhas, `0` skips).
- **Testes de Mutação (StrykerJS):**
  - Rodada focada na feature `features/topology/` (`US-006`, `npx.cmd stryker run --mutate "src/app/features/topology/**/*.ts,!src/app/features/topology/**/*.spec.ts,!src/app/features/topology/**/*.routes.ts"`): **`77,78%`** total (`81,55%` dos mutantes cobertos; `84` mortos, `19` sobreviventes, `5` sem cobertura; acima do threshold mínimo `75%`).
  - Rodada focada na feature `features/versions/` (`US-004`, `npx.cmd stryker run -m "src/app/features/versions/**/*.ts,!src/app/features/versions/**/*.spec.ts"` após reforço dos 6 specs): **`89,72%`** *mutation score* (`249` mortos, `4` timeout, `29` sobreviventes, `0` sem cobertura; `version.model.ts` e `version-snapshot-drawer.component.ts` com `100%`).
  - Baseline global anterior (`US-003`): `82,99%`. Após o reforço de `features/versions/`, a reexecução global (`1803` mutantes) atingiu `61%` (`862/1803`, `17` sobreviventes) antes da interrupção por reinício do servidor (executar `npm.cmd run test:mutation` se desejar regenerar o relatório global unificado).
- **Testes E2E (`npm.cmd run test:e2e`):** `10/10` fluxos em Chromium passando (`0` falhas, `0` skips) tanto com mock *stateful* (`38.2s`) quanto contra o Control Plane real (`$env:E2E_LIVE_BACKEND='true'` + MongoDB 8 + Kafka 4.2.2, `22.9s`):
  - `engines.spec.ts` (`2/2`): `CT-01 -> CT-02 -> CT-03 -> CT-12` (persistência após `page.reload()` e `engineKey` `readonly`) e `CT-11` (`409 RN-001` preservando formulário).
  - `rules.spec.ts` (`2/2`): estado vazio (`404 DRAFT_NOT_FOUND`), filtro de operadores por `FieldType`, reordenação acessível (`Mover regra 2 para cima`), persistência `v0 -> v1` após `page.reload()` e preservação das regras editadas diante de `422 INVALID_RULE_DEFINITION`.
  - `sandbox.spec.ts` (`2/2`): formulário dinâmico sincronizado com aba Editor JSON, avaliação com precisão `BigDecimal`, fallback, saída padrão (`RN-009`) sem match e erro `404 SNAPSHOT_NOT_FOUND`.
  - `versions.spec.ts` (`2/2`): bloqueio `RN-006`, publicação sequencial `v1`/`v2` com `Idempotency-Key`, gaveta *read-only*, simulação `PUBLISHED` e fechamento acessível por `Esc` com persistência após `page.reload()`.
  - `topology.spec.ts` (`2/2`): painel `/topology`, filtros (`engineKey`, `status`, `syncStatus`), badges `ONLINE`/`OFFLINE`/`DEFASADA` (`RN-010`), atualização e visualização das instâncias em `EngineDetailPageComponent`.
- **Suíte E2E Integrada com Evidências (`US-008` / `executar-e2e-us007.ps1`):** execução real em **`16.6s`** (`13.5s` de jornada) com **`34/34` asserções aprovadas** (`17` Sandbox DRAFT + `17` Runtime PUBLISHED `v2`, `0` falhas), convergência *hot-reload* Kafka (`17.06 ms`, `16.84 ms`, `24.52 ms`), Topologia `ONLINE`/`SYNCHRONIZED`, benchmark `10`x por motor (`p95` `14.01 ms`–`16.52 ms`) e geração de `quadro-desempenho.md` (`3.663` bytes), `resultado-execucao.md` (`7.479` bytes) e vídeo `navegacao-portal.webm` (`3.487.948` bytes).
- **Build de Produção & Angular 22+ Audit:** `npm.cmd run build` concluído (`10.429s`) e `56` arquivos `ts`/`html` não-spec auditados com `0` padrões legados (`22/22` `@Component` com `ChangeDetectionStrategy.OnPush`).
