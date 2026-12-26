import { Routes } from '@angular/router';
import { LayoutShellComponent } from './core/layout/layout-shell.component';

export const routes: Routes = [
  {
    path: '',
    component: LayoutShellComponent,
    children: [
      {
        path: '',
        pathMatch: 'full',
        redirectTo: 'overview',
      },
      {
        path: 'overview',
        title: 'Visão geral — Plataforma de Decisão',
        loadComponent: () => import('./features/operations/overview').then((m) => m.OverviewPage),
      },
      {
        path: 'continuity',
        title: 'Continuidade — Plataforma de Decisão',
        loadComponent: () => import('./features/operations/overview').then((m) => m.OverviewPage),
      },
      {
        path: 'evidence',
        title: 'Evidências — Plataforma de Decisão',
        loadComponent: () => import('./features/operations/evidence').then((m) => m.EvidencePage),
      },
      {
        path: 'engines',
        loadChildren: () => import('./features/engines/engines.routes').then((m) => m.ENGINES_ROUTES),
      },
      {
        path: 'kie-engines',
        loadChildren: () =>
          import('./features/kie-engines/kie-engines.routes').then((m) => m.KIE_ENGINES_ROUTES),
        title: 'Motores DMN (KIE) — Plataforma de Decisão',
      },
      {
        path: 'topology',
        loadChildren: () => import('./features/topology/topology.routes').then((m) => m.TOPOLOGY_ROUTES),
      },
      {
        path: 'approvals',
        loadChildren: () => import('./features/approvals/approvals.routes').then((m) => m.APPROVALS_ROUTES),
      },
      {
        path: 'audit',
        loadChildren: () => import('./features/audit/audit.routes').then((m) => m.AUDIT_ROUTES),
        title: 'Auditoria & Decision Trace — Plataforma de Decisão',
      },
      {
        path: 'connectors',
        loadChildren: () =>
          import('./features/connectors/connectors.routes').then((m) => m.CONNECTORS_ROUTES),
        title: 'Conectores de Enriquecimento — Plataforma de Decisão',
      },
      {
        path: 'ml-models',
        loadChildren: () => import('./features/ml-models/ml-models.routes').then((m) => m.ML_MODELS_ROUTES),
        title: 'Modelos ML (PMML/ONNX) — Plataforma de Decisão',
      },
      {
        path: 'promotions',
        loadChildren: () =>
          import('./features/promotions/promotions.routes').then((m) => m.PROMOTIONS_ROUTES),
        title: 'Promoções Multi-Ambiente — Plataforma de Decisão',
      },
      {
        path: 'tenants',
        loadChildren: () => import('./features/tenants/tenants.routes').then((m) => m.TENANTS_ROUTES),
        title: 'Tenants — Plataforma de Decisão',
      },
      {
        path: 'gitops',
        loadChildren: () => import('./features/gitops/gitops.routes').then((m) => m.GITOPS_ROUTES),
        title: 'GitOps — Plataforma de Decisão',
      },
    ],
  },
  {
    path: '**',
    redirectTo: 'overview',
  },
];
