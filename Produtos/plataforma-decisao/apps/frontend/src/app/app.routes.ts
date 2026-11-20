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
    ],
  },
  {
    path: '**',
    redirectTo: 'engines',
  },
];
