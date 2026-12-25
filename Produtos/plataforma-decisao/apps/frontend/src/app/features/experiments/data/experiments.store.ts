import { Injectable, computed, inject, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { ProblemDetail, normalizeHttpError } from '../../../core/models/problem-detail.model';
import {
  CreateExperimentPayload,
  ExperimentDto,
  ShadowComparisonDto,
} from '../models/experiment.model';
import { ExperimentsApiService } from './experiments-api.service';

@Injectable({ providedIn: 'root' })
export class ExperimentsStore {
  private readonly api = inject(ExperimentsApiService);

  private readonly _loading = signal(false);
  private readonly _error = signal<ProblemDetail | null>(null);
  private readonly _active = signal<ExperimentDto | null>(null);
  private readonly _history = signal<readonly ExperimentDto[]>([]);
  private readonly _divergences = signal<readonly ShadowComparisonDto[]>([]);
  private readonly _feedback = signal<string | null>(null);

  readonly loading = this._loading.asReadonly();
  readonly error = this._error.asReadonly();
  readonly active = this._active.asReadonly();
  readonly history = this._history.asReadonly();
  readonly divergences = this._divergences.asReadonly();
  readonly feedback = this._feedback.asReadonly();
  readonly hasActive = computed(() => this._active() !== null);

  async load(engineType: string, engineKey: string): Promise<void> {
    this._loading.set(true);
    this._error.set(null);
    try {
      const [active, hist] = await Promise.all([
        firstValueFrom(this.api.getActive(engineType, engineKey)),
        firstValueFrom(this.api.list(engineType, engineKey, 0, 20)),
      ]);
      this._active.set(active ?? null);
      this._history.set(hist.items ?? []);
      if (active) {
        const div = await firstValueFrom(this.api.divergences(engineType, engineKey, active.id, true, 0, 20));
        this._divergences.set(div.items ?? []);
      } else {
        this._divergences.set([]);
      }
    } catch (err) {
      this._error.set(normalizeHttpError(err));
    } finally {
      this._loading.set(false);
    }
  }

  async create(engineType: string, engineKey: string, payload: CreateExperimentPayload): Promise<boolean> {
    this._error.set(null);
    this._feedback.set(null);
    try {
      const result = (await firstValueFrom(this.api.create(engineType, engineKey, payload))) as { status?: string };
      this._feedback.set(
        result?.status === 'PENDING_APPROVAL'
          ? 'Solicitação enviada para aprovação 4-olhos.'
          : 'Experimento ativado com sucesso.'
      );
      await this.load(engineType, engineKey);
      return true;
    } catch (err) {
      this._error.set(normalizeHttpError(err));
      return false;
    }
  }

  async adjustPercentage(engineType: string, engineKey: string, exp: ExperimentDto, pct: number): Promise<void> {
    this._error.set(null);
    try {
      await firstValueFrom(this.api.updatePercentage(engineType, engineKey, exp.id, pct, exp.version));
      this._feedback.set(`Percentual ajustado para ${pct}% Challenger.`);
      await this.load(engineType, engineKey);
    } catch (err) {
      this._error.set(normalizeHttpError(err));
    }
  }

  async promote(engineType: string, engineKey: string, exp: ExperimentDto, reason: string): Promise<void> {
    this._error.set(null);
    try {
      const res = (await firstValueFrom(this.api.promote(engineType, engineKey, exp.id, reason))) as { status?: string };
      this._feedback.set(
        res?.status === 'PENDING_APPROVAL'
          ? 'Promoção enviada para aprovação 4-olhos.'
          : 'Challenger promovida para 100%.'
      );
      await this.load(engineType, engineKey);
    } catch (err) {
      this._error.set(normalizeHttpError(err));
    }
  }

  async stop(engineType: string, engineKey: string, exp: ExperimentDto, reason: string): Promise<void> {
    this._error.set(null);
    try {
      await firstValueFrom(this.api.stop(engineType, engineKey, exp.id, reason));
      this._feedback.set('Experimento encerrado (100% Champion).');
      await this.load(engineType, engineKey);
    } catch (err) {
      this._error.set(normalizeHttpError(err));
    }
  }
}
