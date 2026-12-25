import { Routes } from '@angular/router';

export const APPROVALS_ROUTES: Routes = [
  {
    path: '',
    loadComponent: () =>
      import('./pages/approvals-list/approvals-list.page').then((m) => m.ApprovalsListPageComponent),
    title: 'Aprovações (4-Olhos) — Plataforma de Decisão',
  },
  {
    path: ':id',
    loadComponent: () =>
      import('./pages/approval-detail/approval-detail.page').then((m) => m.ApprovalDetailPageComponent),
    title: 'Detalhe da Solicitação — Plataforma de Decisão',
  },
];
