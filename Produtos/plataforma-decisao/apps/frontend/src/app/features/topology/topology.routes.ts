import { Routes } from '@angular/router';

export const TOPOLOGY_ROUTES: Routes = [
  {
    path: '',
    title: 'Topologia de Instâncias — Plataforma de Decisão',
    loadComponent: () =>
      import('./pages/topology-dashboard/topology-dashboard.page').then(
        (m) => m.TopologyDashboardPageComponent
      ),
  },
];
