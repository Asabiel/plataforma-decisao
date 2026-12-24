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
├── playwright.e2e-suite.config.ts  # Suíte E2E integrada US-008 (testMatch us007-integrado.spec.ts)
├── playwright.e2e-suite-dmn.config.ts # Suíte E2E integrada US-015 DMN (testMatch us015-dmn-integrado.spec.ts)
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
│   ├── kie-dmn-sandbox.spec.ts     # US-011: Sandbox DMN read-only (Form/JSON, DRAFT/PUBLISHED 404, nós DRD e diagnósticos FEEL)
│   ├── kie-dmn-versions.spec.ts    # US-012: Publicação imutável DMN, gaveta somente leitura (readOnly), simulação PUBLISHED e isolamento /engines
│   └── kie-topology.spec.ts        # US-014: Topologia DMN (/kie-engines/topology), filtros por engineType e instâncias no detalhe DMN
├── e2e-suite/                      # US-008 & US-015: Jornadas E2E integradas com vídeo e relatórios
│   ├── evidence-writer.ts          # Consolidador min/avg/p50/p95/max (US-008)
│   ├── us007-integrado.spec.ts     # Portal + Control Plane + Kafka + 3 runtimes nativos (:8081/:8082/:8083)
│   ├── dmn-evidence-writer.ts      # Consolidador DMN + quadro comparativo (US-015)
│   └── us015-dmn-integrado.spec.ts # Área exclusiva DMN + Control Plane + Kafka + 3 kie-engine-runtime (:8091/:8092/:8093)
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
            ├── topology/           # US-006/US-014: Topologia e heartbeat das instâncias (/topology) com filtro engineType (NATIVE/APACHE_KIE_DMN)
            │   ├── models/         # topology.model.ts (TopologyEngineType, ConnectivityStatus, VersionSyncStatus, InstanceTopologyView)
            │   ├── data/           # TopologyApiService + TopologyStore (Signals, filtros engineKey/engineType/status/syncStatus, getKieEngineInstances)
            │   ├── ui/             # InstanceStatusBadgeComponent, TopologySummaryCardsComponent, AutoRefreshControlsComponent (DestroyRef), EngineTopologyGroupCardComponent (badges KIE DMN / Nativo)
            │   └── pages/          # TopologyDashboardPageComponent (rota /topology + seções em EngineDetailPageComponent e KieEngineDetailPageComponent)
            └── kie-engines/        # US-009..US-014: Área exclusiva Motores DMN (Apache KIE) (/kie-engines), Editor Visual DMN Lazy, Sandbox DMN, Publicação Imutável DMN e Topologia DMN
                ├── models/         # kie-engine.model.ts, kie-dmn-draft.model.ts, kie-dmn-sandbox.model.ts, kie-dmn-version.model.ts
                ├── data/           # KieEnginesApiService, KieEnginesStore, KieDmnDraftApiService, KieDmnDraftStore, DmnEditorLoaderService, KieDmnSandboxApiService, KieDmnSandboxStore, KieVersionsApiService, KieVersionsStore
                ├── ui/             # KieEngineTableComponent, DmnVisualEditorHostComponent (iframe + readOnly + DestroyRef), KieDmnSimulationResultPanelComponent, KiePublishVersionDialogComponent, KieVersionHistoryTableComponent, KieVersionSnapshotDrawerComponent
                ├── pages/          # KieEngineListPageComponent, KieEngineDetailPageComponent, KieEngineFormPageComponent, KieDmnEditorPageComponent, KieDmnSandboxPageComponent, KieVersionsHistoryPageComponent, KieTopologyPageComponent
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
- **Suíte E2E Integrada DMN com Evidências (`US-015` / Apache KIE):** `npm.cmd run test:e2e:us015` (ou preferencialmente `powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\Produtos\plataforma-decisao\e2e-suite\executar-e2e-us015.ps1` na raiz do repositório, com Control Plane `:8080`, Portal `:4200` e os 3 runtimes KIE `:8091/:8092/:8093` ativos)

---

## Qualidade Validada (Fase 5 — `US-001` a `US-017`)

- **Testes Unitários (`npm.cmd test` na `US-016`/`US-017`):** **`62` arquivos / `151` testes Vitest passando** (`0` falhas, `0` skips), cobrindo o card `Execuções (últ. 1 min)`, chip/coluna na topologia e telas de detalhe e exibição opcional de `nodeName`.
- **Testes de Mutação (StrykerJS):**
  - Rodada focada **`US-016`/`US-017`** (`topology-summary-cards.component.ts`, `engine-topology-group-card.component.ts`, `engine-detail.page.ts`): **`94,12%`** total / **`100,00%`** cobertos (`16` mortos, `0` sobreviventes, `1` sem cobertura — `engine-topology-group-card.component.ts` `100,00%`, `engine-detail.page.ts` `87,50%`).
  - Rodada focada nos `10` arquivos da **`US-014`** (`211` mutantes instrumentados): **`86,98%`** total / **`86,98%`** cobertos (`147` mortos, `0` timeout, `22` sobreviventes, **`0` sem cobertura**, `42` erros TS filtrados — `kie-topology.page.ts` **`100,00%`**, `topology-dashboard.page.ts` **`100,00%`**, `engine-topology-group-card.component.ts` **`100,00%`**, `topology-api.service.ts` **`100,00%`**, `kie-engine-detail.page.ts` **`88,89%`**, `instance-status-badge.component.ts` **`87,50%`**, `auto-refresh-controls.component.ts` **`85,00%`**, `topology.store.ts` **`76,06%`**).
  - Rodada focada nos `8` arquivos novos/alterados da **`US-012`** (`545` mutantes instrumentados): **`86,01%`** total / **`86,62%`** cobertos (`369` mortos, `57` sobreviventes, `3` sem cobertura, `116` erros TS filtrados — `kie-dmn-version.model.ts` `94,12%`, `kie-version-history-table.component.ts` `94,12%`, `kie-publish-version-dialog.component.ts` `86,84%`, `kie-versions-api.service.ts` `86,67%`, `kie-versions.store.ts` `85,07%`, `kie-version-snapshot-drawer.component.ts` `84,85%`, `dmn-visual-editor-host.component.ts` `84,21%`, `kie-versions-history.page.ts` `80,00%`).
  - Rodada focada nos `5` arquivos da **`US-011`** (`392` mutantes): **`78,26%`** (`234` mortos, `61` sobreviventes, `4` sem cobertura — `kie-dmn-sandbox-api.service.ts` `100,00%`, `kie-dmn-sandbox.store.ts` `92,31%`, `kie-dmn-sandbox.model.ts` `79,21%`, `kie-dmn-sandbox.page.ts` `69,39%` e `kie-dmn-simulation-result-panel.component.ts` `60,00%`).
  - Rodada focada nos `7` arquivos da **`US-010`**: **`82,39%`** (`248` mortos, `51` sobreviventes, `2` sem cobertura; `dmn-visual-editor-host.component.ts` `92,31%`, `kie-dmn-draft.model.ts` `89,47%`, `kie-dmn-draft.store.ts` `89,33%`, `kie-engine-detail.page.ts` `87,50%`). Na reexecução pós-ajuste E2E sobre os dois arquivos alterados (`dmn-visual-editor-host.component.ts` e `kie-dmn-editor.page.ts`), pontuação combinada de **`79,53%`** (`136` mortos, `33` sobreviventes, `2` sem cobertura).
  - Rodada focada na feature `features/kie-engines/` (`US-009`): **`80,51%`** (`217` mortos, `2` timeout, `53` sobreviventes, `0` sem cobertura).
  - Rodada focada na feature `features/topology/` (`US-006`): **`77,78%`** total (`81,55%` cobertos; `84` mortos, `19` sobreviventes, `5` sem cobertura).
  - Rodada focada na feature `features/versions/` (`US-004`): **`89,72%`** (`249` mortos, `4` timeout, `29` sobreviventes, `0` sem cobertura).
- **Testes E2E (`npx.cmd playwright test` na `US-014`):** **`15/15` fluxos em Chromium passando** em modo mock *stateful* (`14` fluxos regressivos + `kie-topology.spec.ts`):
  - `engines.spec.ts` (`2/2`): `CT-01 -> CT-02 -> CT-03 -> CT-12` (persistência após `page.reload()` e `engineKey` `readonly`) e `CT-11` (`409 RN-001` preservando formulário).
  - `kie-engines.spec.ts` (`1/1`): área exclusiva DMN (KIE), cadastro, duplicidade `409`, busca filtrada, edição e isolamento com motores nativos.
  - `kie-dmn-editor.spec.ts` (`1/1`): carregamento *lazy* do editor visual `@kie-tools/dmn-editor-standalone`, criação de modelo DMN 1.5 padrão com iframe renderizado (`Classificacao`), alternância **Editor Visual DMN** <-> **Código XML (.dmn)**, salvamento `v0`/`v1`, bloqueio XXE (`400 DMN_SECURITY_VIOLATION`) e DMN inválido (`422 INVALID_DMN_MODEL`) preservando XML na tela, importação `.dmn` e download/exportação `.dmn`.
  - `kie-dmn-sandbox.spec.ts` (`1/1`): navegação para `/kie-engines/:engineKey/sandbox`, aviso explícito *read-only*, alternância Formulário <-> Editor JSON com validação sintática client-side, execução em `DRAFT` com expansão de decisões intermediárias do DRD e diagnósticos FEEL, seleção parcial por `decisionNames` e tratamento informativo `404 KIE_SNAPSHOT_NOT_FOUND` ao selecionar `PUBLISHED` sem versão publicada.
  - `kie-dmn-versions.spec.ts` (`1/1`): publicação sequencial `v1`/`v2` via modal acessível, badge `Versão ativa`, status Kafka `SENT`, inspeção em gaveta somente leitura (SHA-256, diagrama DMN `[readOnly]="true"` e XML DMN sem controles de edição, fechamento via `Esc`), simulação imutável `PUBLISHED v1` vs `DRAFT` no Sandbox DMN e validação de segregação da área `/engines`.
  - `rules.spec.ts` (`2/2`): estado vazio (`404 DRAFT_NOT_FOUND`), filtro de operadores por `FieldType`, reordenação acessível (`Mover regra 2 para cima`), persistência `v0 -> v1` após `page.reload()` e preservação das regras editadas diante de `422 INVALID_RULE_DEFINITION`.
  - `sandbox.spec.ts` (`2/2`): formulário dinâmico sincronizado com aba Editor JSON, avaliação com precisão `BigDecimal`, fallback, saída padrão (`RN-009`) sem match e erro `404 SNAPSHOT_NOT_FOUND`.
  - `versions.spec.ts` (`2/2`): bloqueio `RN-006`, publicação sequencial `v1`/`v2` com `Idempotency-Key`, gaveta *read-only*, simulação `PUBLISHED` e fechamento acessível por `Esc` com persistência após `page.reload()`.
  - `topology.spec.ts` (`2/2`): painel `/topology`, filtros (`engineKey`, `status`, `syncStatus`), badges `ONLINE`/`OFFLINE`/`DEFASADA` (`RN-010`), atualização e visualização das instâncias em `EngineDetailPageComponent`.
  - `kie-topology.spec.ts` (`1/1`): navegação exclusiva `/kie-engines/topology`, badges `KIE DMN`/`Nativo`, filtro `Tipo de Motor` em `/topology` e seção **Instâncias DMN em Execução** em `KieEngineDetailPageComponent`.
- **Suíte E2E Integrada com Evidências (`US-008` / `executar-e2e-us007.ps1`):** execução real em **`16.6s`** (`13.5s` de jornada) com **`34/34` asserções aprovadas** (`17` Sandbox DRAFT + `17` Runtime PUBLISHED `v2`, `0` falhas), convergência *hot-reload* Kafka (`17.06 ms`, `16.84 ms`, `24.52 ms`), Topologia `ONLINE`/`SYNCHRONIZED`, benchmark `10`x por motor (`p95` `14.01 ms`–`16.52 ms`) e geração de `quadro-desempenho.md` (`3.663` bytes), `resultado-execucao.md` (`7.479` bytes) e vídeo `navegacao-portal.webm` (`3.487.948` bytes).
- **Suíte E2E Integrada DMN com Evidências (`US-015` / `executar-e2e-us015.ps1`):** execução real em **`11.5 s`** (`13.9 s` Playwright) com **`24/24` asserções aprovadas** (`12` `SANDBOX_DRAFT` + `12` `RUNTIME_PUBLISHED v1`, `0` falhas), compilação prévia KIE `902.38 ms` / `858.13 ms` / `729.43 ms`, convergência Kafka fan-out `996 ms` (`credito-scorecard-dmn`) e `902 ms` (`elegibilidade-seguro-dmn`), latência aquecida Client `p95` `11.31 ms` / `10.34 ms` (Server `evaluationTimeMs` `avg` `1.42 ms` / `0.70 ms`), Topologia `3/3` `ONLINE`/`SYNCHRONIZED` em `APACHE_KIE_DMN`, e artefatos gerados em `evidencias-e2e-dmn/20261221-152219/`: `quadro-desempenho-dmn.md` (`1.890` bytes), `resultado-execucao-dmn.md` (`5.253` bytes) e `navegacao-portal-dmn.webm` (`2.713.647` bytes).
- **Build de Produção & Angular 22+ Audit (`US-014`/`US-015`):** `npm.cmd run build` concluído com chunk inicial em **`295.05 kB`** (`81.14 kB` transfer), chunk *lazy-loaded* `kie-topology-page` em **`6.83 kB`**, chunk *lazy-loaded* dedicado `kie-versions-history-page` em **`34.36 kB`** (`8.38 kB` transfer), chunk *lazy* `kie-dmn-sandbox-page` em `23.69 kB`, chunk *lazy* `kie-dmn-editor-page` em `15.75 kB` e bundle visual `@kie-tools/dmn-editor-standalone` servido estaticamente sob demanda em `/assets/dmn-editor/index.js`; auditoria com `OnPush` em todos os componentes e **`0` diretivas legadas**.
