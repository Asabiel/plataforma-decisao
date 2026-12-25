import { HttpErrorResponse } from '@angular/common/http';
import { TestBed } from '@angular/core/testing';
import { of, throwError } from 'rxjs';
import { TenantContextService } from '../../core/tenant/tenant-context.service';
import { TenantItem, TenantsApiService } from './tenants-api.service';
import { TenantsStore } from './tenants.store';

describe('TenantsStore', () => {
  const t: TenantItem = { tenantId: 't1', displayName: 'T1', description: '', active: true, createdAt: '', updatedAt: '' };
  const tInactive: TenantItem = { ...t, tenantId: 't2', displayName: 'T2', active: false };
  let api: Record<string, ReturnType<typeof vi.fn>>;
  let store: TenantsStore;
  let tenantCtx: TenantContextService;

  beforeEach(() => {
    api = {
      list: vi.fn().mockReturnValue(of([t, tInactive])),
      create: vi.fn().mockReturnValue(of({ ...t, tenantId: 't3', displayName: 'T3' })),
      updateStatus: vi.fn().mockReturnValue(of({ ...t, active: false })),
    };
    TestBed.configureTestingModule({ providers: [{ provide: TenantsApiService, useValue: api }] });
    store = TestBed.inject(TenantsStore);
    tenantCtx = TestBed.inject(TenantContextService);
  });

  it('loads, creates, toggles and captures errors', async () => {
    const err = new HttpErrorResponse({ status: 400, error: { detail: 'Invalido' } });

    api['list'].mockReturnValueOnce(throwError(() => err));
    await store.loadAll();
    expect(store.error()?.detail).toBe('Invalido');
    expect(store.loading()).toBe(false);

    await store.loadAll();
    expect(store.tenants()).toEqual([t, tInactive]);
    expect(tenantCtx.availableTenants()).toEqual(['default', 't1']);
    expect(store.error()).toBeNull();
    expect(store.loading()).toBe(false);

    api['create'].mockReturnValueOnce(throwError(() => err));
    expect(await store.create({ tenantId: 'x', displayName: 'X' })).toBeNull();
    expect(store.error()?.detail).toBe('Invalido');
    expect(store.loading()).toBe(false);

    const created = await store.create({ tenantId: 't3', displayName: 'T3' });
    expect(created?.tenantId).toBe('t3');
    expect(store.tenants()).toHaveLength(3);
    expect(tenantCtx.availableTenants()).toEqual(['default', 't1', 't3']);
    expect(store.error()).toBeNull();
    expect(store.loading()).toBe(false);

    api['updateStatus'].mockReturnValueOnce(throwError(() => err));
    expect(await store.toggleStatus('t1', true)).toBe(false);
    expect(store.error()?.detail).toBe('Invalido');

    expect(await store.toggleStatus('t1', false)).toBe(true);
    expect(store.error()).toBeNull();
    expect(store.tenants().find((x) => x.tenantId === 't1')?.active).toBe(false);
    expect(store.tenants().find((x) => x.tenantId === 't3')?.active).toBe(true);
  });
});
