import { Injectable, computed, inject, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { ProblemDetail, normalizeHttpError } from '../../../core/models/problem-detail.model';
import { EnginesApiService } from '../../engines/data/engines-api.service';
import { EngineResponse } from '../../engines/models/engine.model';
import { RuleDraftResponse, SaveRuleDraftRequest } from '../models/rule-draft.model';
import { RulesDraftApiService } from './rules-draft-api.service';

@Injectable({ providedIn: 'root' })
export class RuleDraftStore {
  private readonly enginesApi = inject(EnginesApiService);
  private readonly draftApi = inject(RulesDraftApiService);

  private readonly _engine = signal<EngineResponse | null>(null);
  private readonly _draft = signal<RuleDraftResponse | null>(null);
  private readonly _hasDraft = signal(false);
  private readonly _loading = signal(false);
  private readonly _saving = signal(false);
  private readonly _dirty = signal(false);
  private readonly _savedSuccess = signal(false);
  private readonly _error = signal<ProblemDetail | null>(null);

  readonly engine = this._engine.asReadonly();
  readonly draft = this._draft.asReadonly();
  readonly hasDraft = this._hasDraft.asReadonly();
  readonly loading = this._loading.asReadonly();
  readonly saving = this._saving.asReadonly();
  readonly dirty = this._dirty.asReadonly();
  readonly savedSuccess = this._savedSuccess.asReadonly();
  readonly error = this._error.asReadonly();

  readonly isEmpty = computed(
    () => !this._loading() && !this._hasDraft() && this._engine() !== null && !this._error()
  );

  async loadEngineAndDraft(engineKey: string): Promise<void> {
    this._loading.set(true);
    this._error.set(null);
    this._savedSuccess.set(false);
    this._dirty.set(false);

    try {
      const engine = await firstValueFrom(this.enginesApi.getByKey(engineKey));
      this._engine.set(engine);
    } catch (error: unknown) {
      this._engine.set(null);
      this._draft.set(null);
      this._hasDraft.set(false);
      this._error.set(normalizeHttpError(error));
      this._loading.set(false);
      return;
    }

    try {
      const draft = await firstValueFrom(this.draftApi.getByEngineKey(engineKey));
      this._draft.set(draft);
      this._hasDraft.set(true);
    } catch (error: unknown) {
      const problem = normalizeHttpError(error);
      if (problem.status === 404 && problem.code === 'DRAFT_NOT_FOUND') {
        this._draft.set(null);
        this._hasDraft.set(false);
      } else {
        this._draft.set(null);
        this._hasDraft.set(false);
        this._error.set(problem);
      }
    } finally {
      this._loading.set(false);
    }
  }

  startNewDraft(): void {
    this._hasDraft.set(true);
    this._dirty.set(true);
    this._savedSuccess.set(false);
    this._error.set(null);
  }

  async saveDraft(
    engineKey: string,
    payload: SaveRuleDraftRequest
  ): Promise<RuleDraftResponse | null> {
    this._saving.set(true);
    this._error.set(null);
    this._savedSuccess.set(false);

    try {
      const saved = await firstValueFrom(this.draftApi.save(engineKey, payload));
      this._draft.set(saved);
      this._hasDraft.set(true);
      this._dirty.set(false);
      this._savedSuccess.set(true);
      return saved;
    } catch (error: unknown) {
      this._error.set(normalizeHttpError(error));
      return null;
    } finally {
      this._saving.set(false);
    }
  }

  markDirty(): void {
    this._dirty.set(true);
    this._savedSuccess.set(false);
  }

  clearError(): void {
    this._error.set(null);
  }
}
