import { TestBed } from '@angular/core/testing';
import { provideZonelessChangeDetection } from '@angular/core';
import { provideRouter, Router } from '@angular/router';
import { vi } from 'vitest';
import { LayoutShellComponent } from './layout-shell.component';
import { AuthService } from '../auth/auth.service';
import { TenantContextService } from '../tenant/tenant-context.service';
import { ChangeRequestsStore } from '../../features/approvals/data/change-requests.store';

describe('Navegação do Portal', () => {
  it('apresenta as rotas agrupadas, o contexto e a rodada válida', async () => {
    const auth = { initialize: vi.fn().mockResolvedValue(undefined) };
    const approvals = { refreshPendingCount: vi.fn(), pendingCount: () => 3 };
    TestBed.configureTestingModule({
      providers: [
        provideZonelessChangeDetection(),
        provideRouter([
          { path: 'overview', children: [] },
          { path: 'engines', children: [] },
        ]),
        { provide: AuthService, useValue: auth },
        { provide: ChangeRequestsStore, useValue: approvals },
      ],
    });
    const tenant = TestBed.inject(TenantContextService);
    tenant.setAvailableTenants(['A']);
    const f = TestBed.createComponent(LayoutShellComponent);
    const router = TestBed.inject(Router);
    f.detectChanges();
    await router.navigateByUrl('/overview?rodada=20261226-090000');
    await f.whenStable();
    const el: HTMLElement = f.nativeElement;
    const links = () => Array.from(el.querySelectorAll('aside a'), (a) => a.getAttribute('href'));
    expect(links()).toEqual(
      [
        'overview',
        'topology',
        'continuity',
        'engines',
        'kie-engines',
        'connectors',
        'ml-models',
        'approvals',
        'promotions',
        'audit',
        'evidence',
        'tenants',
        'gitops',
      ].map((p) => '/' + p + '?rodada=20261226-090000'),
    );
    expect(el.querySelector('.path')?.textContent).toContain('Operação');
    expect(el.querySelector('.path strong')?.textContent).toBe('Visão geral');
    expect(el.querySelector('aside b')?.textContent).toBe('3');
    expect(auth.initialize).toHaveBeenCalledOnce();
    expect(approvals.refreshPendingCount).toHaveBeenCalledOnce();
    expect(el.querySelector('dialog nav')).toBeNull();
    expect(el.querySelector('.desktop')?.getAttribute('aria-expanded')).toBe('true');
    el.querySelector<HTMLButtonElement>('.desktop')!.click();
    f.detectChanges();
    expect(el.querySelector('.compact')).toBeTruthy();
    tenant.activeTenantId.set('B');
    f.detectChanges();
    expect(links()[0]).toBe('/overview');
    const select = el.querySelector('select')!;
    expect(Array.from(select.options, (o) => o.value)).toEqual(['default', 'A', 'B']);
    const persist = vi.spyOn(tenant, 'persistTenant').mockReturnValue(false);
    select.dispatchEvent(new Event('change'));
    expect(persist).not.toHaveBeenCalled();
    select.value = 'A';
    select.dispatchEvent(new Event('change'));
    f.detectChanges();
    expect(persist).toHaveBeenCalledWith('A');
    expect(select.value).toBe('B');
    expect(el.querySelector('[role=alert]')).toBeTruthy();
    tenant.activeTenantId.set('default');
    await router.navigateByUrl('/engines?rodada=x20261226-090000');
    await f.whenStable();
    expect(links()[0]).toBe('/overview');
    expect(el.querySelector('.path strong')?.textContent).toBe('Motores');
  });
});
