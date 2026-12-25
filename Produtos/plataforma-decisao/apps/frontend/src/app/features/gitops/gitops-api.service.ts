import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

export interface GitOpsConfig {
  id: string;
  tenantId: string;
  repositoryUrl: string;
  branch: string;
  pathPrefix: string;
  webhookSecretEnvVarName: string;
  autoCreateChangeRequest: boolean;
  enabled: boolean;
  updatedBy: string;
  updatedAt: string;
}

export interface GitOpsSyncRun {
  id: string;
  configId: string;
  tenantId: string;
  commitSha: string;
  branch: string;
  status: string;
  appliedFiles: string[];
  createdChangeRequestIds: string[];
  errorMessage: string | null;
  receivedAt: string;
}

export interface UpsertGitOpsConfigRequest {
  repositoryUrl: string;
  branch: string;
  pathPrefix: string;
  webhookSecretEnvVarName: string;
  autoCreateChangeRequest: boolean;
  enabled: boolean;
}

@Injectable({ providedIn: 'root' })
export class GitOpsApiService {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = '/api/v1/gitops';

  getConfig(tenantId: string): Observable<GitOpsConfig> {
    return this.http.get<GitOpsConfig>(`${this.baseUrl}/configs/${encodeURIComponent(tenantId)}`);
  }

  upsertConfig(tenantId: string, req: UpsertGitOpsConfigRequest): Observable<GitOpsConfig> {
    return this.http.put<GitOpsConfig>(`${this.baseUrl}/configs/${encodeURIComponent(tenantId)}`, req);
  }

  listSyncRuns(limit = 20): Observable<GitOpsSyncRun[]> {
    return this.http.get<GitOpsSyncRun[]>(`${this.baseUrl}/sync-runs?limit=${limit}`);
  }
}
