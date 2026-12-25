import { HttpClient, HttpHeaders } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

export interface PromotionBundleManifest {
  schemaVersion: string;
  bundleId: string;
  sourceEnvironment: string;
  sourceTenantId: string;
  engineType: string;
  engineKey: string;
  versionNumber: number;
  exportedAt: string;
  exportedBy: string;
  payload: Record<string, unknown>;
  requiredConnectorKeys: string[];
  requiredMlModelRefs: string[];
  checksumSha256: string;
  signatureAlgorithm: string;
  signatureBase64: string;
  signingKeyId: string;
}

export interface PromotionRecord {
  id: string;
  bundleId: string;
  tenantId: string;
  sourceEnvironment: string;
  targetEnvironment: string;
  engineType: string;
  engineKey: string;
  sourceVersionNumber: number;
  targetVersionNumber: number | null;
  mode: 'AS_DRAFT' | 'PROMOTE';
  status: string;
  changeRequestId: string | null;
  checksumSha256: string;
  signatureAlgorithm: string;
  importedBy: string;
  importedAt: string;
}

@Injectable({ providedIn: 'root' })
export class PromotionsApiService {
  private readonly http = inject(HttpClient);

  exportBundle(engineType: 'NATIVE' | 'APACHE_KIE_DMN', engineKey: string, version: number): Observable<PromotionBundleManifest> {
    const base = engineType === 'APACHE_KIE_DMN' ? 'kie-engines' : 'engines';
    return this.http.post<PromotionBundleManifest>(
      `/api/v1/${base}/${encodeURIComponent(engineKey)}/versions/${version}/export-bundle`,
      {},
    );
  }

  importBundle(
    bundle: PromotionBundleManifest,
    mode: 'AS_DRAFT' | 'PROMOTE',
    reason: string,
    idempotencyKey?: string,
  ): Observable<PromotionRecord> {
    const headers = idempotencyKey ? new HttpHeaders({ 'Idempotency-Key': idempotencyKey }) : undefined;
    return this.http.post<PromotionRecord>('/api/v1/promotions/import', { bundle, mode, reason }, { headers });
  }

  listHistory(engineKey = ''): Observable<PromotionRecord[]> {
    const suffix = engineKey.trim() ? `?engineKey=${encodeURIComponent(engineKey.trim())}` : '';
    return this.http.get<PromotionRecord[]>(`/api/v1/promotions/history${suffix}`);
  }
}
