import { Injectable, computed, inject, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { ProblemDetail, normalizeHttpError } from '../../../core/models/problem-detail.model';
import {
  CreateEngineRequest,
  ENGINE_LIMITS,
  EngineResponse,
  EngineSummaryResponse,
  ListEnginesParams,
  UpdateEngineRequest,
} from '../models/engine.model';
import { EnginesApiService } from './engines-api.service';

@Injectable({ providedIn: 'root' })
export class EnginesStore {
  private readonly api = inject(EnginesApiService);

  private readonly _engines = signal<readonly EngineSummaryResponse[]>([]);
  private readonly _selectedEngine = signal<EngineResponse | null>(null);
  private readonly _page = signal(0);
  private readonly _size = signal<number>(ENGINE_LIMITS.defaultPageSize);
  private readonly _totalElements = signal(0);
  private readonly _totalPages = signal(0);
  private readonly _sort = signal('createdAt,desc');
  private readonly _search = signal('');
  private readonly _loading = signal(false);
  private readonly _saving = signal(false);
  private readonly _error = signal<ProblemDetail | null>(null);

  readonly engines = this._engines.asReadonly();
  readonly selectedEngine = this._selectedEngine.asReadonly();
  readonly page = this._page.asReadonly();
  readonly size = this._size.asReadonly();
  readonly totalElements = this._totalElements.asReadonly();
  readonly totalPages = this._totalPages.asReadonly();
  readonly sort = this._sort.asReadonly();
  readonly search = this._search.asReadonly();
  readonly loading = this._loading.asReadonly();
  readonly saving = this._saving.asReadonly();
  readonly error = this._error.asReadonly();

  readonly isEmpty = computed(() => !this._loading() && !this._error() && this._engines().length === 0);
  readonly hasPreviousPage = computed(() => this._page() > 0);
  readonly hasNextPage = computed(() => this._page() + 1 < this._totalPages());

  async loadEngines(overrides: ListEnginesParams = {}): Promise<void> {
    const nextPage = overrides.page ?? this._page();
    const nextSize = overrides.size ?? this._size();
    const nextSort = overrides.sort ?? this._sort();
    const nextSearch = overrides.search !== undefined ? overrides.search : this._search();

    this._page.set(nextPage);
    this._size.set(nextSize);
    this._sort.set(nextSort);
    this._search.set(nextSearch);
    this._loading.set(true);
    this._error.set(null);

    try {
      const response = await firstValueFrom(
        this.api.list({ page: nextPage, size: nextSize, sort: nextSort, search: nextSearch })
      );
      this._engines.set(response.items);
      this._page.set(response.page);
      this._size.set(response.size);
      this._totalElements.set(response.totalElements);
      this._totalPages.set(response.totalPages);
    } catch (error: unknown) {
      this._error.set(normalizeHttpError(error));
    } finally {
      this._loading.set(false);
    }
  }

  async loadEngineByKey(engineKey: string): Promise<EngineResponse | null> {
    this._loading.set(true);
    this._error.set(null);

    try {
      const engine = await firstValueFrom(this.api.getByKey(engineKey));
      this._selectedEngine.set(engine);
      return engine;
    } catch (error: unknown) {
      this._selectedEngine.set(null);
      this._error.set(normalizeHttpError(error));
      return null;
    } finally {
      this._loading.set(false);
    }
  }

  async createEngine(payload: CreateEngineRequest): Promise<EngineResponse | null> {
    this._saving.set(true);
    this._error.set(null);

    try {
      const created = await firstValueFrom(this.api.create(payload));
      this._selectedEngine.set(created);
      return created;
    } catch (error: unknown) {
      this._error.set(normalizeHttpError(error));
      return null;
    } finally {
      this._saving.set(false);
    }
  }

  async updateEngine(engineKey: string, payload: UpdateEngineRequest): Promise<EngineResponse | null> {
    this._saving.set(true);
    this._error.set(null);

    try {
      const updated = await firstValueFrom(this.api.update(engineKey, payload));
      this._selectedEngine.set(updated);
      return updated;
    } catch (error: unknown) {
      this._error.set(normalizeHttpError(error));
      return null;
    } finally {
      this._saving.set(false);
    }
  }

  clearError(): void {
    this._error.set(null);
  }

  resetSelectedEngine(): void {
    this._selectedEngine.set(null);
  }
}
