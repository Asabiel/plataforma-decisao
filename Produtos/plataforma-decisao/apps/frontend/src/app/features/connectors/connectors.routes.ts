import { Routes } from '@angular/router';

export const CONNECTORS_ROUTES: Routes = [
  {
    path: '',
    loadComponent: () =>
      import('./pages/connectors-list/connectors-list.page').then((m) => m.ConnectorsListPageComponent),
  },
];
