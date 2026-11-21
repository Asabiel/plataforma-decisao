import { Injectable, computed, inject, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { ProblemDetail, normalizeHttpError } from '../../../core/models/problem-detail.model';
import { EnginesApiService } from '../../engines/data/engines-api.service';
import { EngineResponse } from '../../engines/models/engine.model';
import {
  SandboxInputMode,
  SimulationResponse,
  SimulationTarget,
} from '../models/sandbox.model';
import { SandboxApiService } from './sandbox-api.service';

@Injectable({ providedIn: 'root' })
export class SandboxStore {
  private readonly enginesApi = inject(EnginesApiService);
  private readonly sandboxApi = inject(SandboxApiService);

  private readonly _engine = signal<EngineResponse | null>(null);
  private readonly _target = signal<SimulationTarget>('DRAFT');
  private readonly _versionNumber = signal<number | null>(null);
  private readonly _inputMode = signal<SandboxInputMode>('FORM');
  private readonly _loadingEngine = signal(false);
  private readonly _running = signal(false);
  private readonly _result = signal<SimulationResponse | null>(null);
  private readonly _error = signal<ProblemDetail | null>(null);

  readonly engine = this._engine.asReadonly();
  readonly target = this._target.asReadonly();
  readonly versionNumber = this._versionNumber.asReadonly();
  readonly inputMode = this._inputMode.asReadonly();
  readonly loadingEngine = this._loadingEngine.asReadonly();
  readonly running = this._running.asReadonly();
  readonly result = this._result.asReadonly();
  readonly error = this._error.asReadonly();

  readonly canSimulate = computed(
    () => !this._loadingEngine() && !this._running() && this._engine() !== null
  );

  async loadEngine(
    engineKey: string,
    initialTarget: SimulationTarget = 'DRAFT',
    initialVersion: number | null = null
  ): Promise<void> {
    this._loadingEngine.set(true);
    this._error.set(null);
    this._result.set(null);
    this._target.set(initialTarget);
    this._versionNumber.set(initialTarget === 'PUBLISHED' ? initialVersion : null);
    this._inputMode.set('FORM');

    try {
      const loaded = await firstValueFrom(this.enginesApi.getByKey(engineKey));
      this._engine.set(loaded);
    } catch (err: unknown) {
      this._engine.set(null);
      this._error.set(normalizeHttpError(err));
    } finally {
      this._loadingEngine.set(false);
    }
  }

  setTarget(nextTarget: SimulationTarget): void {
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

  setInputMode(mode: SandboxInputMode): void {
    this._inputMode.set(mode);
  }

  async simulate(
    engineKey: string,
    input: Readonly<Record<string, unknown>>
  ): Promise<SimulationResponse | null> {
    this._running.set(true);
    this._error.set(null);

    try {
      const response = await firstValueFrom(
        this.sandboxApi.simulate(engineKey, {
          target: this._target(),
          versionNumber: this._target() === 'PUBLISHED' ? this._versionNumber() : null,
          input,
        })
      );
      this._result.set(response);
      return response;
    } catch (err: unknown) {
      this._error.set(normalizeHttpError(err));
      return null;
    } finally {
      this._running.set(false);
    }
  }

  clearError(): void {
    this._error.set(null);
  }
}
