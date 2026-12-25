import { Injectable, inject, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { ProblemDetail, normalizeHttpError } from '../../../core/models/problem-detail.model';
import {
  BacktestDivergenceDto,
  BacktestJobDto,
  SubmitBacktestMetadata,
} from '../models/backtest.model';
import { BacktestingApiService } from './backtesting-api.service';

@Injectable({ providedIn: 'root' })
export class BacktestingStore {
  private readonly api = inject(BacktestingApiService);

  private readonly _loading = signal(false);
  private readonly _error = signal<ProblemDetail | null>(null);
  private readonly _jobs = signal<readonly BacktestJobDto[]>([]);
  private readonly _selected = signal<BacktestJobDto | null>(null);
  private readonly _divergences = signal<readonly BacktestDivergenceDto[]>([]);
  private readonly _filterTransition = signal<{ from: string; to: string } | null>(null);

  readonly loading = this._loading.asReadonly();
  readonly error = this._error.asReadonly();
  readonly jobs = this._jobs.asReadonly();
  readonly selected = this._selected.asReadonly();
  readonly divergences = this._divergences.asReadonly();
  readonly filterTransition = this._filterTransition.asReadonly();

  async loadJobs(engineType: string, engineKey: string): Promise<void> {
    this._loading.set(true);
    this._error.set(null);
    try {
      const page = await firstValueFrom(this.api.list(engineType, engineKey));
      this._jobs.set(page.items ?? []);
    } catch (err) {
      this._error.set(normalizeHttpError(err));
    } finally {
      this._loading.set(false);
    }
  }

  async submit(
    engineType: string,
    engineKey: string,
    metadata: SubmitBacktestMetadata,
    file: File | null
  ): Promise<boolean> {
    this._error.set(null);
    try {
      const created = await firstValueFrom(this.api.submit(engineType, engineKey, metadata, file));
      this._selected.set(created);
      await this.loadJobs(engineType, engineKey);
      return true;
    } catch (err) {
      this._error.set(normalizeHttpError(err));
      return false;
    }
  }

  async selectJob(engineType: string, engineKey: string, jobId: string): Promise<void> {
    this._error.set(null);
    this._filterTransition.set(null);
    try {
      const job = await firstValueFrom(this.api.detail(engineType, engineKey, jobId));
      this._selected.set(job);
      if (job.status === 'COMPLETED') {
        const div = await firstValueFrom(this.api.divergences(engineType, engineKey, jobId));
        this._divergences.set(div.items ?? []);
      } else {
        this._divergences.set([]);
      }
    } catch (err) {
      this._error.set(normalizeHttpError(err));
    }
  }

  async filterByTransition(engineType: string, engineKey: string, from: string, to: string): Promise<void> {
    const job = this._selected();
    if (!job) return;
    this._filterTransition.set({ from, to });
    try {
      const div = await firstValueFrom(this.api.divergences(engineType, engineKey, job.id, from, to));
      this._divergences.set(div.items ?? []);
    } catch (err) {
      this._error.set(normalizeHttpError(err));
    }
  }

  async cancel(engineType: string, engineKey: string, jobId: string): Promise<void> {
    this._error.set(null);
    try {
      const updated = await firstValueFrom(this.api.cancel(engineType, engineKey, jobId));
      this._selected.set(updated);
      await this.loadJobs(engineType, engineKey);
    } catch (err) {
      this._error.set(normalizeHttpError(err));
    }
  }

  exportUrl(engineType: string, engineKey: string, jobId: string, format: 'json' | 'csv'): string {
    return this.api.exportUrl(engineType, engineKey, jobId, format);
  }
}
