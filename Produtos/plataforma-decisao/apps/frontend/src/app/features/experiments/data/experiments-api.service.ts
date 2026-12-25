import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import {
  CreateExperimentPayload,
  ExperimentDto,
  PagedResult,
  ShadowComparisonDto,
} from '../models/experiment.model';

@Injectable({ providedIn: 'root' })
export class ExperimentsApiService {
  private readonly http = inject(HttpClient);

  private base(engineType: string, engineKey: string): string {
    const seg = engineType === 'APACHE_KIE_DMN' ? 'kie-engines' : 'engines';
    return `/api/v1/${seg}/${encodeURIComponent(engineKey)}/experiments`;
  }

  getActive(engineType: string, engineKey: string): Observable<ExperimentDto | null> {
    return this.http.get<ExperimentDto | null>(`${this.base(engineType, engineKey)}/active`);
  }

  list(engineType: string, engineKey: string, page = 0, size = 20): Observable<PagedResult<ExperimentDto>> {
    const params = new HttpParams().set('page', page).set('size', size);
    return this.http.get<PagedResult<ExperimentDto>>(this.base(engineType, engineKey), { params });
  }

  create(engineType: string, engineKey: string, payload: CreateExperimentPayload): Observable<unknown> {
    return this.http.post<unknown>(this.base(engineType, engineKey), payload);
  }

  updatePercentage(
    engineType: string,
    engineKey: string,
    id: string,
    challengerPercentage: number,
    version: number
  ): Observable<ExperimentDto> {
    return this.http.patch<ExperimentDto>(`${this.base(engineType, engineKey)}/${encodeURIComponent(id)}`, {
      challengerPercentage,
      version,
    });
  }

  promote(engineType: string, engineKey: string, id: string, reason: string): Observable<unknown> {
    return this.http.post<unknown>(`${this.base(engineType, engineKey)}/${encodeURIComponent(id)}/promote`, {
      reason,
    });
  }

  stop(engineType: string, engineKey: string, id: string, reason: string): Observable<ExperimentDto> {
    return this.http.post<ExperimentDto>(`${this.base(engineType, engineKey)}/${encodeURIComponent(id)}/stop`, {
      reason,
    });
  }

  divergences(
    engineType: string,
    engineKey: string,
    id: string,
    onlyDivergent = true,
    page = 0,
    size = 20
  ): Observable<PagedResult<ShadowComparisonDto>> {
    const params = new HttpParams()
      .set('page', page)
      .set('size', size)
      .set('onlyDivergent', onlyDivergent);
    return this.http.get<PagedResult<ShadowComparisonDto>>(
      `${this.base(engineType, engineKey)}/${encodeURIComponent(id)}/divergences`,
      { params }
    );
  }
}
