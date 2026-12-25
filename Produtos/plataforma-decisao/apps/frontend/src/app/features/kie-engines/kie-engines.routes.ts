import { Routes } from '@angular/router';

export const KIE_ENGINES_ROUTES: Routes = [
  {
    path: '',
    loadComponent: () =>
      import('./pages/kie-engine-list/kie-engine-list.page').then((m) => m.KieEngineListPageComponent),
  },
  {
    path: 'new',
    loadComponent: () =>
      import('./pages/kie-engine-form/kie-engine-form.page').then((m) => m.KieEngineFormPageComponent),
  },
  {
    path: 'topology',
    loadComponent: () =>
      import('./pages/kie-topology/kie-topology.page').then((m) => m.KieTopologyPageComponent),
  },
  {
    path: ':engineKey',
    loadComponent: () =>
      import('./pages/kie-engine-detail/kie-engine-detail.page').then((m) => m.KieEngineDetailPageComponent),
  },
  {
    path: ':engineKey/edit',
    loadComponent: () =>
      import('./pages/kie-engine-form/kie-engine-form.page').then((m) => m.KieEngineFormPageComponent),
  },
  {
    path: ':engineKey/editor',
    loadComponent: () =>
      import('./pages/kie-dmn-editor/kie-dmn-editor.page').then((m) => m.KieDmnEditorPageComponent),
  },
  {
    path: ':engineKey/versions',
    loadComponent: () =>
      import('./pages/kie-versions-history/kie-versions-history.page').then(
        (m) => m.KieVersionsHistoryPageComponent
      ),
  },
  {
    path: ':engineKey/versions/diff',
    loadComponent: () =>
      import('../versions/pages/version-diff/version-diff.page').then(
        (m) => m.VersionDiffPageComponent
      ),
    data: { engineType: 'APACHE_KIE_DMN' },
  },
  {
    path: ':engineKey/tests',
    loadComponent: () =>
      import('../regression/pages/regression-suite/regression-suite.page').then(
        (m) => m.RegressionSuitePageComponent
      ),
    data: { engineType: 'APACHE_KIE_DMN' },
  },
  {
    path: ':engineKey/sandbox',
    loadComponent: () =>
      import('./pages/kie-dmn-sandbox/kie-dmn-sandbox.page').then((m) => m.KieDmnSandboxPageComponent),
  },
  {
    path: ':engineKey/experiments',
    loadComponent: () =>
      import('../experiments/pages/experiments/experiments.page').then(
        (m) => m.ExperimentsPageComponent
      ),
    data: { engineType: 'APACHE_KIE_DMN' },
  },
  {
    path: ':engineKey/backtesting',
    loadComponent: () =>
      import('../backtesting/pages/backtesting/backtesting.page').then(
        (m) => m.BacktestingPageComponent
      ),
    data: { engineType: 'APACHE_KIE_DMN' },
  },
  {
    path: ':engineKey/analytics',
    loadComponent: () =>
      import('../analytics/pages/analytics/analytics.page').then(
        (m) => m.AnalyticsPageComponent
      ),
    data: { engineType: 'APACHE_KIE_DMN' },
  },
];
