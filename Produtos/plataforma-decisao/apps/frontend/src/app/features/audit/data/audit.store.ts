import { Injectable, inject, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { ProblemDetail, normalizeHttpError } from '../../../core/models/problem-detail.model';
import { AuditDetailDto, AuditFilterParams, AuditSummaryDto } from '../models/audit.model';
import { AuditApiService } from './audit-api.service';

@Injectable({ providedIn: 'root' })
export class AuditStore {
  private readonly api = inject(AuditApiService);

  private readonly _loading = signal(false);
  private readonly _error = signal<ProblemDetail | null>(null);
  private readonly _items = signal<readonly AuditSummaryDto[]>([]);
  private readonly _total = signal(0);
  private readonly _detail = signal<AuditDetailDto | null>(null);

  readonly loading = this._loading.asReadonly();
  readonly error = this._error.asReadonly();
  readonly items = this._items.asReadonly();
  readonly total = this._total.asReadonly();
  readonly detail = this._detail.asReadonly();

  async search(filter: AuditFilterParams): Promise<void> {
    this._loading.set(true);
    this._error.set(null);
    try {
      const res = await firstValueFrom(this.api.search(filter));
      this._items.set(res.items ?? []);
      this._total.set(res.totalElements ?? 0);
    } catch (err) {
      this._error.set(normalizeHttpError(err));
    } finally {
      this._loading.set(false);
    }
  }

  async loadDetail(decisionId: string): Promise<void> {
    this._loading.set(true);
    this._error.set(null);
    try {
      const res = await firstValueFrom(this.api.getDetail(decisionId));
      this._detail.set(res);
    } catch (err) {
      this._error.set(normalizeHttpError(err));
    } finally {
      this._loading.set(false);
    }
  }
}
