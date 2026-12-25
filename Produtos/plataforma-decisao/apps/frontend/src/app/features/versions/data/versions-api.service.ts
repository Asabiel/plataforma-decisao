import { HttpClient, HttpHeaders, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { PagedResponse } from '../../engines/models/engine.model';
import {
  NativeVersionDiffResponse,
  PendingApprovalResponse,
  PublishRuleRequest,
  RollbackRequest,
  RuleSnapshotResponse,
  RuleVersionSummaryResponse,
} from '../models/version.model';

@Injectable({ providedIn: 'root' })
export class VersionsApiService {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = '/api/v1/engines';

  listVersions(
    engineKey: string,
    page = 0,
    size = 20
  ): Observable<PagedResponse<RuleVersionSummaryResponse>> {
    const params = new HttpParams().set('page', String(page)).set('size', String(size));
    return this.http.get<PagedResponse<RuleVersionSummaryResponse>>(
      `${this.baseUrl}/${encodeURIComponent(engineKey)}/versions`,
      { params }
    );
  }

  getVersion(engineKey: string, versionNumber: number): Observable<RuleSnapshotResponse> {
    return this.http.get<RuleSnapshotResponse>(
      `${this.baseUrl}/${encodeURIComponent(engineKey)}/versions/${versionNumber}`
    );
  }

  getLatestVersion(engineKey: string): Observable<RuleSnapshotResponse> {
    return this.http.get<RuleSnapshotResponse>(
      `${this.baseUrl}/${encodeURIComponent(engineKey)}/versions/latest`
    );
  }

  publish(
    engineKey: string,
    request: PublishRuleRequest,
    idempotencyKey?: string
  ): Observable<RuleSnapshotResponse> {
    let headers = new HttpHeaders();
    const trimmedKey = idempotencyKey?.trim();
    if (trimmedKey && trimmedKey.length > 0) {
      headers = headers.set('Idempotency-Key', trimmedKey);
    }
    return this.http.post<RuleSnapshotResponse>(
      `${this.baseUrl}/${encodeURIComponent(engineKey)}/publish`,
      request,
      { headers }
    );
  }

  getDiff(engineKey: string, from: string, to: string): Observable<NativeVersionDiffResponse> {
    const params = new HttpParams().set('from', from).set('to', to);
    return this.http.get<NativeVersionDiffResponse>(
      `${this.baseUrl}/${encodeURIComponent(engineKey)}/versions/diff`,
      { params }
    );
  }

  rollback(
    engineKey: string,
    versionNumber: number,
    request: RollbackRequest,
    idempotencyKey?: string
  ): Observable<RuleSnapshotResponse | PendingApprovalResponse> {
    let headers = new HttpHeaders();
    const trimmedKey = idempotencyKey?.trim();
    if (trimmedKey && trimmedKey.length > 0) {
      headers = headers.set('Idempotency-Key', trimmedKey);
    }
    return this.http.post<RuleSnapshotResponse | PendingApprovalResponse>(
      `${this.baseUrl}/${encodeURIComponent(engineKey)}/versions/${versionNumber}/rollback`,
      request,
      { headers }
    );
  }
}
