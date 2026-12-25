import { Routes } from '@angular/router';

export const AUDIT_ROUTES: Routes = [
  {
    path: '',
    loadComponent: () => import('./pages/audit-list/audit-list.page').then((m) => m.AuditListPageComponent),
  },
  {
    path: ':decisionId',
    loadComponent: () => import('./pages/audit-detail/audit-detail.page').then((m) => m.AuditDetailPageComponent),
  },
];
