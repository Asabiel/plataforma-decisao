import { Injectable, computed, inject, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { ProblemDetail, normalizeHttpError } from '../../../core/models/problem-detail.model';
import { KieDmnDraftResponse } from '../models/kie-dmn-draft.model';
import {
  KieSandboxInputMode,
  KieSimulationTarget,
  SimulateKieDmnRequest,
  SimulateKieDmnResponse,
} from '../models/kie-dmn-sandbox.model';
import { KieEngineResponse } from '../models/kie-engine.model';
import { KieDmnDraftApiService } from './kie-dmn-draft-api.service';
import { KieDmnSandboxApiService } from './kie-dmn-sandbox-api.service';
import { KieEnginesApiService } from './kie-engines-api.service';

@Injectable({ providedIn: 'root' })
export class KieDmnSandboxStore {
  private readonly enginesApi = inject(KieEnginesApiService);
  private readonly draftApi = inject(KieDmnDraftApiService);
  private readonly sandboxApi = inject(KieDmnSandboxApiService);

  private readonly _engine = signal<KieEngineResponse | null>(null);
  private readonly _draft = signal<KieDmnDraftResponse | null>(null);
  private readonly _result = signal<SimulateKieDmnResponse | null>(null);
  private readonly _loading = signal(false);
  private readonly _simulating = signal(false);
  private readonly _error = signal<ProblemDetail | null>(null);
  private readonly _target = signal<KieSimulationTarget>('DRAFT');
  private readonly _versionNumber = signal<number | null>(null);
  private readonly _inputMode = signal<KieSandboxInputMode>('FORM');

  readonly engine = this._engine.asReadonly();
  readonly draft = this._draft.asReadonly();
  readonly result = this._result.asReadonly();
  readonly loading = this._loading.asReadonly();
  readonly simulating = this._simulating.asReadonly();
  readonly error = this._error.asReadonly();
  readonly target = this._target.asReadonly();
  readonly versionNumber = this._versionNumber.asReadonly();
  readonly inputMode = this._inputMode.asReadonly();
  readonly hasDraft = computed(() => this._draft() !== null);
  readonly canSimulate = computed(
    () => !this._loading() && !this._simulating() && this._engine() !== null
  );

  async loadContext(
    engineKey: string,
    initialTarget: KieSimulationTarget = 'DRAFT',
    initialVersion: number | null = null
  ): Promise<void> {
    this._loading.set(true);
    this._error.set(null);
    this._result.set(null);
    this._draft.set(null);
    this._target.set(initialTarget);
    this._versionNumber.set(initialTarget === 'PUBLISHED' ? initialVersion : null);
    this._inputMode.set('FORM');

    try {
      const loadedEngine = await firstValueFrom(this.enginesApi.getByKey(engineKey));
      this._engine.set(loadedEngine);
    } catch (err: unknown) {
      this._engine.set(null);
      this._error.set(normalizeHttpError(err));
      this._loading.set(false);
      return;
    }

    try {
      const loadedDraft = await firstValueFrom(this.draftApi.getDraft(engineKey));
      this._draft.set(loadedDraft);
    } catch (err: unknown) {
      const problem = normalizeHttpError(err);
      if (problem.status !== 404 || problem.code !== 'KIE_DRAFT_NOT_FOUND') {
        this._error.set(problem);
      }
      this._draft.set(null);
    } finally {
      this._loading.set(false);
    }
  }

  setTarget(nextTarget: KieSimulationTarget): void {
    this._target.set(nextTarget);
    if (nextTarget === 'DRAFT') {
      this._versionNumber.set(null);
    }
    this._error.set(null);
    this._result.set(null);
  }

  setVersionNumber(version: number | null): void {
    this._versionNumber.set(version);
  }

  setInputMode(mode: KieSandboxInputMode): void {
    this._inputMode.set(mode);
  }

  async simulate(
    engineKey: string,
    request: SimulateKieDmnRequest
  ): Promise<SimulateKieDmnResponse | null> {
    this._simulating.set(true);
    this._error.set(null);

    try {
      const response = await firstValueFrom(this.sandboxApi.simulate(engineKey, request));
      this._result.set(response);
      return response;
    } catch (err: unknown) {
      this._error.set(normalizeHttpError(err));
      return null;
    } finally {
      this._simulating.set(false);
    }
  }

  clearResult(): void {
    this._result.set(null);
  }

  clearError(): void {
    this._error.set(null);
  }

  reset(): void {
    this._engine.set(null);
    this._draft.set(null);
    this._result.set(null);
    this._loading.set(false);
    this._simulating.set(false);
    this._error.set(null);
    this._target.set('DRAFT');
    this._versionNumber.set(null);
    this._inputMode.set('FORM');
  }
}
