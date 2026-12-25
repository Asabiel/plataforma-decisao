import { HttpClient, HttpHeaders, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { PagedResponse } from '../models/kie-engine.model';
import {
  KieDmnDiffResponse,
  KieDmnSnapshotResponse,
  KieDmnVersionSummaryResponse,
  PendingApprovalResponse,
  PublishKieDmnRequest,
  RollbackRequest,
} from '../models/kie-dmn-version.model';

@Injectable({ providedIn: 'root' })
export class KieVersionsApiService {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = '/api/v1/kie-engines';

  listVersions(
    engineKey: string,
    page = 0,
    size = 20
  ): Observable<PagedResponse<KieDmnVersionSummaryResponse>> {
    const params = new HttpParams().set('page', String(page)).set('size', String(size));
    return this.http.get<PagedResponse<KieDmnVersionSummaryResponse>>(
      `${this.baseUrl}/${encodeURIComponent(engineKey)}/versions`,
      { params }
    );
  }

  getVersion(engineKey: string, versionNumber: number): Observable<KieDmnSnapshotResponse> {
    return this.http.get<KieDmnSnapshotResponse>(
      `${this.baseUrl}/${encodeURIComponent(engineKey)}/versions/${versionNumber}`
    );
  }

  getLatestVersion(engineKey: string): Observable<KieDmnSnapshotResponse> {
    return this.http.get<KieDmnSnapshotResponse>(
      `${this.baseUrl}/${encodeURIComponent(engineKey)}/versions/latest`
    );
  }

  publish(
    engineKey: string,
    request: PublishKieDmnRequest,
    idempotencyKey?: string
  ): Observable<KieDmnSnapshotResponse> {
    let headers = new HttpHeaders();
    const trimmedKey = idempotencyKey?.trim();
    if (trimmedKey && trimmedKey.length > 0) {
      headers = headers.set('Idempotency-Key', trimmedKey);
    }
    return this.http.post<KieDmnSnapshotResponse>(
      `${this.baseUrl}/${encodeURIComponent(engineKey)}/publish`,
      request,
      { headers }
    );
  }

  getDiff(engineKey: string, from: string, to: string): Observable<KieDmnDiffResponse> {
    const params = new HttpParams().set('from', from).set('to', to);
    return this.http.get<KieDmnDiffResponse>(
      `${this.baseUrl}/${encodeURIComponent(engineKey)}/versions/diff`,
      { params }
    );
  }

  rollback(
    engineKey: string,
    versionNumber: number,
    request: RollbackRequest,
    idempotencyKey?: string
  ): Observable<KieDmnSnapshotResponse | PendingApprovalResponse> {
    let headers = new HttpHeaders();
    const trimmedKey = idempotencyKey?.trim();
    if (trimmedKey && trimmedKey.length > 0) {
      headers = headers.set('Idempotency-Key', trimmedKey);
    }
    return this.http.post<KieDmnSnapshotResponse | PendingApprovalResponse>(
      `${this.baseUrl}/${encodeURIComponent(engineKey)}/versions/${versionNumber}/rollback`,
      request,
      { headers }
    );
  }
}
