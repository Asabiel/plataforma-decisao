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
];
