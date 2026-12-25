import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

export interface TenantItem {
  tenantId: string;
  displayName: string;
  description: string;
  active: boolean;
  createdAt: string;
  updatedAt: string;
}

@Injectable({ providedIn: 'root' })
export class TenantsApiService {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = '/api/v1/tenants';

  list(): Observable<TenantItem[]> {
    return this.http.get<TenantItem[]>(this.baseUrl);
  }

  create(req: { tenantId: string; displayName: string; description?: string }): Observable<TenantItem> {
    return this.http.post<TenantItem>(this.baseUrl, req);
  }

  updateStatus(tenantId: string, active: boolean): Observable<TenantItem> {
    return this.http.patch<TenantItem>(`${this.baseUrl}/${encodeURIComponent(tenantId)}`, { active });
  }
}
