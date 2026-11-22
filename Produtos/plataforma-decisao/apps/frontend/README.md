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
│   ├── topology.spec.ts            # US-006: Painel de topologia, filtros ONLINE/OFFLINE/DEFASADA e instâncias no detalhe do motor
│   ├── kie-engines.spec.ts         # US-009: Área exclusiva Motores DMN (KIE), cadastro/edição, 409 e segregação com /engines
│   ├── kie-dmn-editor.spec.ts      # US-010: Editor visual DMN lazy (@kie-tools/dmn-editor-standalone), anti-XXE, 512 KB, import/export .dmn
│   └── kie-dmn-sandbox.spec.ts     # US-011: Sandbox DMN read-only (Form/JSON, DRAFT/PUBLISHED 404, nós DRD e diagnósticos FEEL)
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
            ├── topology/           # US-006: Topologia e heartbeat das instâncias (/topology)
            │   ├── models/         # topology.model.ts (ConnectivityStatus, VersionSyncStatus, InstanceTopologyView)
            │   ├── data/           # TopologyApiService + TopologyStore (Signals, filtros engineKey/status/syncStatus)
            │   ├── ui/             # InstanceStatusBadgeComponent, TopologySummaryCardsComponent, AutoRefreshControlsComponent (DestroyRef), EngineTopologyGroupCardComponent
            │   └── pages/          # TopologyDashboardPageComponent (rota /topology + seção em EngineDetailPageComponent)
            └── kie-engines/        # US-009/US-010/US-011: Área exclusiva Motores DMN (Apache KIE) (/kie-engines), Editor Visual DMN Lazy e Sandbox DMN read-only
                ├── models/         # kie-engine.model.ts, kie-dmn-draft.model.ts, kie-dmn-sandbox.model.ts (buildDefaultSandboxInput, JSON parser, inferência de tipo)
                ├── data/           # KieEnginesApiService, KieEnginesStore, KieDmnDraftApiService, KieDmnDraftStore, DmnEditorLoaderService, KieDmnSandboxApiService, KieDmnSandboxStore
                ├── ui/             # KieEngineTableComponent, DmnVisualEditorHostComponent (iframe + DestroyRef), KieDmnSimulationResultPanelComponent (nós DRD + diagnósticos FEEL)
                ├── pages/          # KieEngineListPageComponent, KieEngineDetailPageComponent (+ CTAs Editor/Sandbox), KieEngineFormPageComponent, KieDmnEditorPageComponent, KieDmnSandboxPageComponent
                └── kie-engines.routes.ts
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

## Qualidade Validada (Fase 5 — `US-001` a `US-011`)

- **Testes Unitários (`npm.cmd test` na `US-011`):** **`54` arquivos / `134` testes Vitest passando** (`0` falhas, `0` skips), cobrindo todas as features existentes mais os novos testes do Sandbox DMN (`kie-dmn-sandbox.model.spec.ts`, `kie-dmn-sandbox-api.service.spec.ts`, `kie-dmn-sandbox.store.spec.ts`, `kie-dmn-simulation-result-panel.component.spec.ts`, `kie-dmn-sandbox.page.spec.ts` e atualização de `kie-engine-detail.page.spec.ts`).
- **Testes de Mutação (StrykerJS):**
  - Rodada focada nos `5` arquivos da **`US-011`** (`392` mutantes): **`78,26%`** (`234` mortos, `61` sobreviventes, `4` sem cobertura — `kie-dmn-sandbox-api.service.ts` `100,00%`, `kie-dmn-sandbox.store.ts` `92,31%`, `kie-dmn-sandbox.model.ts` `79,21%`, `kie-dmn-sandbox.page.ts` `69,39%` e `kie-dmn-simulation-result-panel.component.ts` `60,00%`).
  - Rodada focada nos `7` arquivos da **`US-010`**: **`82,39%`** (`248` mortos, `51` sobreviventes, `2` sem cobertura; `dmn-visual-editor-host.component.ts` `92,31%`, `kie-dmn-draft.model.ts` `89,47%`, `kie-dmn-draft.store.ts` `89,33%`, `kie-engine-detail.page.ts` `87,50%`). Na reexecução pós-ajuste E2E sobre os dois arquivos alterados (`dmn-visual-editor-host.component.ts` e `kie-dmn-editor.page.ts`), pontuação combinada de **`79,53%`** (`136` mortos, `33` sobreviventes, `2` sem cobertura).
  - Rodada focada na feature `features/kie-engines/` (`US-009`): **`80,51%`** (`217` mortos, `2` timeout, `53` sobreviventes, `0` sem cobertura).
  - Rodada focada na feature `features/topology/` (`US-006`): **`77,78%`** total (`81,55%` cobertos; `84` mortos, `19` sobreviventes, `5` sem cobertura).
  - Rodada focada na feature `features/versions/` (`US-004`): **`89,72%`** (`249` mortos, `4` timeout, `29` sobreviventes, `0` sem cobertura).
- **Testes E2E (`npx.cmd playwright test` na `US-011`):** **`13/13` fluxos em Chromium passando** em modo mock *stateful* (`29.0s`, `0` falhas, `0` skips) — `12` fluxos existentes + `kie-dmn-sandbox.spec.ts` (`830ms`):
  - `engines.spec.ts` (`2/2`): `CT-01 -> CT-02 -> CT-03 -> CT-12` (persistência após `page.reload()` e `engineKey` `readonly`) e `CT-11` (`409 RN-001` preservando formulário).
  - `kie-engines.spec.ts` (`1/1`): área exclusiva DMN (KIE), cadastro, duplicidade `409`, busca filtrada, edição e isolamento com motores nativos.
  - `kie-dmn-editor.spec.ts` (`1/1`): carregamento *lazy* do editor visual `@kie-tools/dmn-editor-standalone`, criação de modelo DMN 1.5 padrão com iframe renderizado (`Classificacao`), alternância **Editor Visual DMN** <-> **Código XML (.dmn)**, salvamento `v0`/`v1`, bloqueio XXE (`400 DMN_SECURITY_VIOLATION`) e DMN inválido (`422 INVALID_DMN_MODEL`) preservando XML na tela, importação `.dmn` e download/exportação `.dmn`.
  - `kie-dmn-sandbox.spec.ts` (`1/1`): navegação para `/kie-engines/:engineKey/sandbox`, aviso explícito *read-only*, alternância Formulário <-> Editor JSON com validação sintática client-side, execução em `DRAFT` com expansão de decisões intermediárias do DRD e diagnósticos FEEL, seleção parcial por `decisionNames` e tratamento informativo `404 KIE_SNAPSHOT_NOT_FOUND` ao selecionar `PUBLISHED` sem versão publicada.
  - `rules.spec.ts` (`2/2`): estado vazio (`404 DRAFT_NOT_FOUND`), filtro de operadores por `FieldType`, reordenação acessível (`Mover regra 2 para cima`), persistência `v0 -> v1` após `page.reload()` e preservação das regras editadas diante de `422 INVALID_RULE_DEFINITION`.
  - `sandbox.spec.ts` (`2/2`): formulário dinâmico sincronizado com aba Editor JSON, avaliação com precisão `BigDecimal`, fallback, saída padrão (`RN-009`) sem match e erro `404 SNAPSHOT_NOT_FOUND`.
  - `versions.spec.ts` (`2/2`): bloqueio `RN-006`, publicação sequencial `v1`/`v2` com `Idempotency-Key`, gaveta *read-only*, simulação `PUBLISHED` e fechamento acessível por `Esc` com persistência após `page.reload()`.
  - `topology.spec.ts` (`2/2`): painel `/topology`, filtros (`engineKey`, `status`, `syncStatus`), badges `ONLINE`/`OFFLINE`/`DEFASADA` (`RN-010`), atualização e visualização das instâncias em `EngineDetailPageComponent`.
- **Suíte E2E Integrada com Evidências (`US-008` / `executar-e2e-us007.ps1`):** execução real em **`16.6s`** (`13.5s` de jornada) com **`34/34` asserções aprovadas** (`17` Sandbox DRAFT + `17` Runtime PUBLISHED `v2`, `0` falhas), convergência *hot-reload* Kafka (`17.06 ms`, `16.84 ms`, `24.52 ms`), Topologia `ONLINE`/`SYNCHRONIZED`, benchmark `10`x por motor (`p95` `14.01 ms`–`16.52 ms`) e geração de `quadro-desempenho.md` (`3.663` bytes), `resultado-execucao.md` (`7.479` bytes) e vídeo `navegacao-portal.webm` (`3.487.948` bytes).
- **Build de Produção & Angular 22+ Audit (`US-011`):** `npm.cmd run build` concluído com chunk inicial em **`295.05 kB`** (`main` `290.99 kB` / `79.97 kB` transfer), chunk *lazy-loaded* `kie-dmn-sandbox-page` em **`23.69 kB`** (`6.69 kB` transfer), chunk *lazy* `kie-dmn-editor-page` em `20.35 kB` e bundle visual `@kie-tools/dmn-editor-standalone` servido estaticamente sob demanda em `/assets/dmn-editor/index.js`; auditoria `features/kie-engines/` com **`8/8` componentes `OnPush`** e **`0` diretivas legadas** (`*ngIf`/`*ngFor`/`NgModule` em arquivos de produção).
