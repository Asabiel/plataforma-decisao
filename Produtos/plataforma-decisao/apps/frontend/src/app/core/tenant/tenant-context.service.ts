import { Injectable, signal } from '@angular/core';

const STORAGE_KEY = 'pd.activeTenantId';

@Injectable({ providedIn: 'root' })
export class TenantContextService {
  private readonly initialTenant = readStoredTenant();
  readonly activeTenantId = signal<string>(this.initialTenant);
  readonly availableTenants = signal<string[]>(['default']);

  setTenant(tenantId: string): void {
    const normalized = tenantId?.trim() || 'default';
    this.activeTenantId.set(normalized);
    try {
      globalThis.sessionStorage?.setItem(STORAGE_KEY, normalized);
    } catch {
      // ignora restrição de storage
    }
  }

  setAvailableTenants(tenants: string[]): void {
    const unique = Array.from(new Set(['default', ...tenants.filter((t) => !!t?.trim())]));
    this.availableTenants.set(unique);
  }
}

function readStoredTenant(): string {
  try {
    return globalThis.sessionStorage?.getItem(STORAGE_KEY)?.trim() || 'default';
  } catch {
    return 'default';
  }
}
