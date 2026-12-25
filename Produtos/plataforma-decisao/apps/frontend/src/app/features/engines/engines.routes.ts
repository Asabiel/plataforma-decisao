import { Routes } from '@angular/router';

export const ENGINES_ROUTES: Routes = [
  {
    path: '',
    loadComponent: () => import('./pages/engine-list/engine-list.page').then((m) => m.EngineListPageComponent),
  },
  {
    path: 'new',
    loadComponent: () => import('./pages/engine-form/engine-form.page').then((m) => m.EngineFormPageComponent),
  },
  {
    path: ':engineKey',
    loadComponent: () => import('./pages/engine-detail/engine-detail.page').then((m) => m.EngineDetailPageComponent),
  },
  {
    path: ':engineKey/edit',
    loadComponent: () => import('./pages/engine-form/engine-form.page').then((m) => m.EngineFormPageComponent),
  },
  {
    path: ':engineKey/rules',
    loadComponent: () =>
      import('../rules/pages/decision-table-editor/decision-table-editor.page').then(
        (m) => m.DecisionTableEditorPageComponent
      ),
  },
  {
    path: ':engineKey/sandbox',
    loadComponent: () =>
      import('../sandbox/pages/sandbox/sandbox.page').then((m) => m.SandboxPageComponent),
  },
  {
    path: ':engineKey/versions',
    loadComponent: () =>
      import('../versions/pages/versions-history/versions-history.page').then(
        (m) => m.VersionsHistoryPageComponent
      ),
  },
  {
    path: ':engineKey/versions/diff',
    loadComponent: () =>
      import('../versions/pages/version-diff/version-diff.page').then(
        (m) => m.VersionDiffPageComponent
      ),
    data: { engineType: 'NATIVE' },
  },
  {
    path: ':engineKey/tests',
    loadComponent: () =>
      import('../regression/pages/regression-suite/regression-suite.page').then(
        (m) => m.RegressionSuitePageComponent
      ),
    data: { engineType: 'NATIVE' },
  },
  {
    path: ':engineKey/experiments',
    loadComponent: () =>
      import('../experiments/pages/experiments/experiments.page').then(
        (m) => m.ExperimentsPageComponent
      ),
    data: { engineType: 'NATIVE' },
  },
  {
    path: ':engineKey/backtesting',
    loadComponent: () =>
      import('../backtesting/pages/backtesting/backtesting.page').then(
        (m) => m.BacktestingPageComponent
      ),
    data: { engineType: 'NATIVE' },
  },
  {
    path: ':engineKey/analytics',
    loadComponent: () =>
      import('../analytics/pages/analytics/analytics.page').then(
        (m) => m.AnalyticsPageComponent
      ),
    data: { engineType: 'NATIVE' },
  },
];
