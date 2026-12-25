import { Injectable, inject, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { ProblemDetail, normalizeHttpError } from '../../core/models/problem-detail.model';
import { TenantContextService } from '../../core/tenant/tenant-context.service';
import { TenantItem, TenantsApiService } from './tenants-api.service';

@Injectable({ providedIn: 'root' })
export class TenantsStore {
  private readonly api = inject(TenantsApiService);
  private readonly tenantCtx = inject(TenantContextService);

  readonly tenants = signal<TenantItem[]>([]);
  readonly loading = signal(false);
  readonly error = signal<ProblemDetail | null>(null);

  async loadAll(): Promise<void> {
    this.loading.set(true);
    this.error.set(null);
    try {
      const items = await firstValueFrom(this.api.list());
      this.tenants.set(items);
      this.tenantCtx.setAvailableTenants(items.filter((t) => t.active).map((t) => t.tenantId));
    } catch (err) {
      this.error.set(normalizeHttpError(err));
    } finally {
      this.loading.set(false);
    }
  }

  async create(req: { tenantId: string; displayName: string; description?: string }): Promise<TenantItem | null> {
    this.loading.set(true);
    this.error.set(null);
    try {
      const created = await firstValueFrom(this.api.create(req));
      this.tenants.update((list) => [...list, created]);
      this.tenantCtx.setAvailableTenants(this.tenants().filter((t) => t.active).map((t) => t.tenantId));
      return created;
    } catch (err) {
      this.error.set(normalizeHttpError(err));
      return null;
    } finally {
      this.loading.set(false);
    }
  }

  async toggleStatus(tenantId: string, active: boolean): Promise<boolean> {
    this.error.set(null);
    try {
      const updated = await firstValueFrom(this.api.updateStatus(tenantId, active));
      this.tenants.update((list) => list.map((t) => (t.tenantId === tenantId ? updated : t)));
      return true;
    } catch (err) {
      this.error.set(normalizeHttpError(err));
      return false;
    }
  }
}
