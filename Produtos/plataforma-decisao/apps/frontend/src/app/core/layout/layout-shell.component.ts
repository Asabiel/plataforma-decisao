import { NgTemplateOutlet } from '@angular/common';
import { toSignal } from '@angular/core/rxjs-interop';
import { filter, map } from 'rxjs';
import { NavigationEnd, Router } from '@angular/router';
import { ChangeDetectionStrategy, Component, computed, OnInit, inject, signal } from '@angular/core';
import { RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { AuthService } from '../auth/auth.service';
import { TenantContextService } from '../tenant/tenant-context.service';
import { ChangeRequestsStore } from '../../features/approvals/data/change-requests.store';

@Component({
  selector: 'app-layout-shell',
  standalone: true,
  imports: [NgTemplateOutlet, RouterOutlet, RouterLink, RouterLinkActive],
  templateUrl: './layout-shell.component.html',
  styleUrl: './layout-shell.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class LayoutShellComponent implements OnInit {
  protected readonly storageError = signal(false);
  protected readonly drawerOpen = signal(false);
  protected readonly collapsed = signal(false);
  protected readonly groups = [
    {
      name: 'Operação',
      links: [
        {
          path: 'overview',
          label: 'Visão geral',
          icon: 'M3 3h7v7H3z M14 3h7v7h-7z M3 14h7v7H3z M14 14h7v7h-7z',
        },
        {
          path: 'topology',
          label: 'Topologia',
          icon: 'M9 3h6v5H9z M12 8v4 M5 16v-4h14v4 M2 16h6v5H2z M16 16h6v5h-6z',
        },
        { path: 'continuity', label: 'Continuidade', icon: 'M2 12h5l3-8 4 16 3-8h5' },
      ],
    },
    {
      name: 'Autoria',
      links: [
        { path: 'engines', label: 'Motores', icon: 'M12 2 2 7l10 5 10-5z M2 12l10 5 10-5 M2 17l10 5 10-5' },
        { path: 'kie-engines', label: 'Motores DMN (KIE)', icon: 'M12 2 22 12 12 22 2 12z M8 12h8' },
        { path: 'connectors', label: 'Conectores', icon: 'M8 3v5m8-5v5M5 8h14v3a7 7 0 0 1-14 0z M12 18v4' },
        {
          path: 'ml-models',
          label: 'Modelos ML',
          icon: 'M6 6h12v12H6z M9 2v4m6-4v4m-6 12v4m6-4v4M2 9h4m12 0h4M2 15h4m12 0h4',
        },
      ],
    },
    {
      name: 'Governança',
      links: [
        { path: 'approvals', label: 'Aprovações', icon: 'M4 3h16v18H4z M8 12l3 3 5-6' },
        { path: 'promotions', label: 'Promoções', icon: 'M5 11l7-7 7 7 M12 4v16' },
        { path: 'audit', label: 'Auditoria', icon: 'M17 10a7 7 0 1 1-14 0 7 7 0 1 1 14 0 M15 15l6 6' },
        { path: 'evidence', label: 'Evidências', icon: 'M5 2h10l4 4v16H5z M9 10h6m-6 4h6m-6 4h4' },
      ],
    },
    {
      name: 'Administração',
      links: [
        {
          path: 'tenants',
          label: 'Tenants',
          icon: 'M5 22V3h14v19M9 7h1m4 0h1m-6 4h1m4 0h1m-6 4h1m4 0h1M2 22h20',
        },
        {
          path: 'gitops',
          label: 'GitOps',
          icon: 'M6 3v13 M9 19a3 3 0 1 1-6 0 3 3 0 1 1 6 0 M21 6a3 3 0 1 1-6 0 3 3 0 1 1 6 0 M18 9q0 6-10 8',
        },
      ],
    },
  ];
  private readonly router = inject(Router);
  private readonly url = toSignal(
    this.router.events.pipe(
      filter((event) => event instanceof NavigationEnd),
      map((event) => event.urlAfterRedirects),
    ),
    { initialValue: this.router.url },
  );
  protected readonly current = computed(() => {
    const path = this.url().split(/[/?#]/)[1];
    return this.groups
      .flatMap((g) => g.links.map((l) => ({ ...l, group: g.name })))
      .find((l) => l.path === path);
  });
  protected readonly run = computed(() => {
    const id = this.router.parseUrl(this.url()).queryParams['rodada'];
    return this.tenant.activeTenantId() === 'default' && /^\d{8}-\d{6}$/.test(id) ? { rodada: id } : {};
  });
  protected readonly environment = location.host;
  protected readonly tenants = computed(() => [
    ...new Set([...this.tenant.availableTenants(), this.tenant.activeTenantId()]),
  ]);
  protected readonly auth = inject(AuthService);
  protected readonly tenant = inject(TenantContextService);
  protected readonly changeRequests = inject(ChangeRequestsStore);

  ngOnInit(): void {
    void this.auth.initialize().then(() => this.changeRequests.refreshPendingCount());
  }

  protected onTenantChange(event: Event): void {
    const value = (event.target as HTMLSelectElement).value;
    if (value === this.tenant.activeTenantId()) return;
    if (
      document.querySelector('main form.ng-dirty') &&
      !confirm('Descartar as alterações do formulário e trocar de tenant?')
    ) {
      (event.target as HTMLSelectElement).value = this.tenant.activeTenantId();
      return;
    }
    if (!this.tenant.persistTenant(value)) {
      (event.target as HTMLSelectElement).value = this.tenant.activeTenantId();
      this.storageError.set(true);
      return;
    }
    // Reiniciar os stores de escopo global antes de consultar o novo tenant.
    location.reload();
  }
}
