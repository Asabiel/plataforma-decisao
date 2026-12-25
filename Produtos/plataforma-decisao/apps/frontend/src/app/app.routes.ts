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
        redirectTo: 'engines',
      },
      {
        path: 'engines',
        loadChildren: () => import('./features/engines/engines.routes').then((m) => m.ENGINES_ROUTES),
      },
      {
        path: 'kie-engines',
        loadChildren: () => import('./features/kie-engines/kie-engines.routes').then((m) => m.KIE_ENGINES_ROUTES),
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
        loadChildren: () => import('./features/connectors/connectors.routes').then((m) => m.CONNECTORS_ROUTES),
        title: 'Conectores de Enriquecimento — Plataforma de Decisão',
      },
    ],
  },
  {
    path: '**',
    redirectTo: 'engines',
  },
];
