import { Injectable, computed, inject, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { ProblemDetail, normalizeHttpError } from '../../../core/models/problem-detail.model';
import { KieDmnDraftResponse, SaveKieDmnDraftRequest } from '../models/kie-dmn-draft.model';
import { KieEngineResponse } from '../models/kie-engine.model';
import { KieDmnDraftApiService } from './kie-dmn-draft-api.service';
import { KieEnginesApiService } from './kie-engines-api.service';

@Injectable({ providedIn: 'root' })
export class KieDmnDraftStore {
  private readonly enginesApi = inject(KieEnginesApiService);
  private readonly draftApi = inject(KieDmnDraftApiService);

  private readonly _engine = signal<KieEngineResponse | null>(null);
  private readonly _draft = signal<KieDmnDraftResponse | null>(null);
  private readonly _loading = signal(false);
  private readonly _saving = signal(false);
  private readonly _error = signal<ProblemDetail | null>(null);
  private readonly _draftNotFound = signal(false);

  readonly engine = this._engine.asReadonly();
  readonly draft = this._draft.asReadonly();
  readonly loading = this._loading.asReadonly();
  readonly saving = this._saving.asReadonly();
  readonly error = this._error.asReadonly();
  readonly isEmpty = computed(() => !this._loading() && !this._error() && this._draftNotFound());

  async loadContext(engineKey: string): Promise<void> {
    this._loading.set(true);
    this._error.set(null);
    this._draftNotFound.set(false);
    this._draft.set(null);

    try {
      const engine = await firstValueFrom(this.enginesApi.getByKey(engineKey));
      this._engine.set(engine);
    } catch (error: unknown) {
      this._engine.set(null);
      this._error.set(normalizeHttpError(error));
      this._loading.set(false);
      return;
    }

    await this.loadDraftOnly(engineKey);
  }

  async loadOptionalDraft(engineKey: string): Promise<KieDmnDraftResponse | null> {
    this._draftNotFound.set(false);
    try {
      const draft = await firstValueFrom(this.draftApi.getDraft(engineKey));
      this._draft.set(draft);
      return draft;
    } catch (error: unknown) {
      const problem = normalizeHttpError(error);
      if (problem.status === 404 && problem.code === 'KIE_DRAFT_NOT_FOUND') {
        this._draft.set(null);
        this._draftNotFound.set(true);
        return null;
      }
      this._draft.set(null);
      return null;
    }
  }

  async saveDraft(
    engineKey: string,
    payload: SaveKieDmnDraftRequest,
    actorId?: string
  ): Promise<KieDmnDraftResponse | null> {
    this._saving.set(true);
    this._error.set(null);

    try {
      const saved = await firstValueFrom(this.draftApi.saveDraft(engineKey, payload, actorId));
      this._draft.set(saved);
      this._draftNotFound.set(false);
      return saved;
    } catch (error: unknown) {
      this._error.set(normalizeHttpError(error));
      return null;
    } finally {
      this._saving.set(false);
    }
  }

  setClientError(problem: ProblemDetail): void {
    this._error.set(problem);
  }

  clearError(): void {
    this._error.set(null);
  }

  reset(): void {
    this._engine.set(null);
    this._draft.set(null);
    this._loading.set(false);
    this._saving.set(false);
    this._error.set(null);
    this._draftNotFound.set(false);
  }

  private async loadDraftOnly(engineKey: string): Promise<void> {
    try {
      const draft = await firstValueFrom(this.draftApi.getDraft(engineKey));
      this._draft.set(draft);
      this._draftNotFound.set(false);
    } catch (error: unknown) {
      const problem = normalizeHttpError(error);
      if (problem.status === 404 && problem.code === 'KIE_DRAFT_NOT_FOUND') {
        this._draft.set(null);
        this._draftNotFound.set(true);
      } else {
        this._draft.set(null);
        this._error.set(problem);
      }
    } finally {
      this._loading.set(false);
    }
  }
}
