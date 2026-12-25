import { Injectable, computed, inject, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { ProblemDetail, normalizeHttpError } from '../../../core/models/problem-detail.model';
import {
  AnalyticsSummaryDto,
  AnalyticsWindow,
  DeadRuleDto,
  DriftAlertDto,
  RuleHitRateDto,
} from '../models/analytics.model';
import { AnalyticsApiService } from './analytics-api.service';

@Injectable({ providedIn: 'root' })
export class AnalyticsStore {
  private readonly api = inject(AnalyticsApiService);

  private readonly _loading = signal(false);
  private readonly _error = signal<ProblemDetail | null>(null);
  private readonly _window = signal<AnalyticsWindow>('24h');
  private readonly _summary = signal<AnalyticsSummaryDto | null>(null);
  private readonly _hitRates = signal<readonly RuleHitRateDto[]>([]);
  private readonly _deadRules = signal<readonly DeadRuleDto[]>([]);
  private readonly _driftAlerts = signal<readonly DriftAlertDto[]>([]);
  private readonly _acknowledging = signal<string | null>(null);

  readonly loading = this._loading.asReadonly();
  readonly error = this._error.asReadonly();
  readonly window = this._window.asReadonly();
  readonly summary = this._summary.asReadonly();
  readonly hitRates = this._hitRates.asReadonly();
  readonly deadRules = this._deadRules.asReadonly();
  readonly driftAlerts = this._driftAlerts.asReadonly();
  readonly acknowledging = this._acknowledging.asReadonly();

  readonly openAlertsCount = computed(() =>
    this._driftAlerts().filter((a) => a.status === 'OPEN').length,
  );

  async loadAll(engineType: string, engineKey: string, window?: AnalyticsWindow): Promise<void> {
    const selectedWindow = window ?? this._window();
    this._window.set(selectedWindow);
    this._loading.set(true);
    this._error.set(null);
    try {
      const [summary, hitRates, deadRules, alerts] = await Promise.all([
        firstValueFrom(this.api.getSummary(engineType, engineKey, selectedWindow)),
        firstValueFrom(this.api.getRuleHitRates(engineType, engineKey, selectedWindow)),
        firstValueFrom(this.api.getDeadRules(engineType, engineKey, 30)),
        firstValueFrom(this.api.getDriftAlerts(engineType, engineKey)),
      ]);
      this._summary.set(summary);
      this._hitRates.set(hitRates ?? []);
      this._deadRules.set(deadRules ?? []);
      this._driftAlerts.set(alerts.items ?? []);
    } catch (err) {
      this._error.set(normalizeHttpError(err));
    } finally {
      this._loading.set(false);
    }
  }

  async acknowledge(engineType: string, engineKey: string, alertId: string, note?: string): Promise<boolean> {
    this._acknowledging.set(alertId);
    this._error.set(null);
    try {
      const updated = await firstValueFrom(this.api.acknowledgeAlert(engineType, engineKey, alertId, note));
      this._driftAlerts.update((list) =>
        list.map((item) => (item.id === alertId ? updated : item)),
      );
      return true;
    } catch (err) {
      this._error.set(normalizeHttpError(err));
      return false;
    } finally {
      this._acknowledging.set(null);
    }
  }
}
