import { Injectable, inject, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { ProblemDetail, normalizeHttpError } from '../../core/models/problem-detail.model';
import { GitOpsApiService, GitOpsConfig, GitOpsSyncRun, UpsertGitOpsConfigRequest } from './gitops-api.service';

@Injectable({ providedIn: 'root' })
export class GitOpsStore {
  private readonly api = inject(GitOpsApiService);

  readonly config = signal<GitOpsConfig | null>(null);
  readonly syncRuns = signal<GitOpsSyncRun[]>([]);
  readonly loading = signal(false);
  readonly error = signal<ProblemDetail | null>(null);

  async load(tenantId: string): Promise<void> {
    this.loading.set(true);
    this.error.set(null);
    try {
      this.syncRuns.set(await firstValueFrom(this.api.listSyncRuns()));
    } catch (err) {
      this.error.set(normalizeHttpError(err));
    }
    try {
      this.config.set(await firstValueFrom(this.api.getConfig(tenantId)));
    } catch {
      this.config.set(null);
    } finally {
      this.loading.set(false);
    }
  }

  async saveConfig(tenantId: string, req: UpsertGitOpsConfigRequest): Promise<GitOpsConfig | null> {
    this.loading.set(true);
    this.error.set(null);
    try {
      const saved = await firstValueFrom(this.api.upsertConfig(tenantId, req));
      this.config.set(saved);
      return saved;
    } catch (err) {
      this.error.set(normalizeHttpError(err));
      return null;
    } finally {
      this.loading.set(false);
    }
  }
}
