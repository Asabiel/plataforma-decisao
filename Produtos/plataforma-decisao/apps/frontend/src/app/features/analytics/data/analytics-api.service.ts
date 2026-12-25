import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { PagedResponse } from '../../engines/models/engine.model';
import {
  AnalyticsSummaryDto,
  AnalyticsWindow,
  DeadRuleDto,
  DriftAlertDto,
  DriftAlertStatus,
  RuleHitRateDto,
} from '../models/analytics.model';

@Injectable({ providedIn: 'root' })
export class AnalyticsApiService {
  private readonly http = inject(HttpClient);

  private basePath(engineType: string, engineKey: string): string {
    const segment = engineType === 'APACHE_KIE_DMN' ? 'kie-engines' : 'engines';
    return `/api/v1/${segment}/${encodeURIComponent(engineKey)}/analytics`;
  }

  getSummary(engineType: string, engineKey: string, window: AnalyticsWindow): Observable<AnalyticsSummaryDto> {
    const params = new HttpParams().set('window', window);
    return this.http.get<AnalyticsSummaryDto>(`${this.basePath(engineType, engineKey)}/summary`, { params });
  }

  getRuleHitRates(engineType: string, engineKey: string, window: AnalyticsWindow): Observable<readonly RuleHitRateDto[]> {
    const params = new HttpParams().set('window', window);
    return this.http.get<readonly RuleHitRateDto[]>(`${this.basePath(engineType, engineKey)}/rule-hit-rate`, { params });
  }

  getDeadRules(engineType: string, engineKey: string, days = 30): Observable<readonly DeadRuleDto[]> {
    const params = new HttpParams().set('days', String(days));
    return this.http.get<readonly DeadRuleDto[]>(`${this.basePath(engineType, engineKey)}/dead-rules`, { params });
  }

  getDriftAlerts(
    engineType: string,
    engineKey: string,
    status?: DriftAlertStatus,
  ): Observable<PagedResponse<DriftAlertDto>> {
    let params = new HttpParams().set('page', '0').set('size', '50');
    if (status) {
      params = params.set('status', status);
    }
    return this.http.get<PagedResponse<DriftAlertDto>>(`${this.basePath(engineType, engineKey)}/drift-alerts`, { params });
  }

  acknowledgeAlert(engineType: string, engineKey: string, alertId: string, note?: string): Observable<DriftAlertDto> {
    return this.http.post<DriftAlertDto>(
      `${this.basePath(engineType, engineKey)}/drift-alerts/${encodeURIComponent(alertId)}/acknowledge`,
      { note: note ?? '' },
    );
  }
}
