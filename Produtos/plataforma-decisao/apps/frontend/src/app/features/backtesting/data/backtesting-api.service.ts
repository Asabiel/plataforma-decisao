import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { PagedResult } from '../../experiments/models/experiment.model';
import {
  BacktestDivergenceDto,
  BacktestJobDto,
  SubmitBacktestMetadata,
} from '../models/backtest.model';

@Injectable({ providedIn: 'root' })
export class BacktestingApiService {
  private readonly http = inject(HttpClient);

  private base(engineType: string, engineKey: string): string {
    const seg = engineType === 'APACHE_KIE_DMN' ? 'kie-engines' : 'engines';
    return `/api/v1/${seg}/${encodeURIComponent(engineKey)}/backtests`;
  }

  submit(
    engineType: string,
    engineKey: string,
    metadata: SubmitBacktestMetadata,
    file: File | null
  ): Observable<BacktestJobDto> {
    const form = new FormData();
    form.append('metadata', JSON.stringify(metadata));
    if (file) {
      form.append('file', file, file.name);
    }
    return this.http.post<BacktestJobDto>(this.base(engineType, engineKey), form);
  }

  list(engineType: string, engineKey: string, page = 0, size = 20): Observable<PagedResult<BacktestJobDto>> {
    const params = new HttpParams().set('page', page).set('size', size);
    return this.http.get<PagedResult<BacktestJobDto>>(this.base(engineType, engineKey), { params });
  }

  detail(engineType: string, engineKey: string, jobId: string): Observable<BacktestJobDto> {
    return this.http.get<BacktestJobDto>(`${this.base(engineType, engineKey)}/${encodeURIComponent(jobId)}`);
  }

  cancel(engineType: string, engineKey: string, jobId: string): Observable<BacktestJobDto> {
    return this.http.post<BacktestJobDto>(
      `${this.base(engineType, engineKey)}/${encodeURIComponent(jobId)}/cancel`,
      {}
    );
  }

  divergences(
    engineType: string,
    engineKey: string,
    jobId: string,
    fromValue?: string | null,
    toValue?: string | null,
    page = 0,
    size = 20
  ): Observable<PagedResult<BacktestDivergenceDto>> {
    let params = new HttpParams().set('page', page).set('size', size);
    if (fromValue) params = params.set('fromValue', fromValue);
    if (toValue) params = params.set('toValue', toValue);
    return this.http.get<PagedResult<BacktestDivergenceDto>>(
      `${this.base(engineType, engineKey)}/${encodeURIComponent(jobId)}/divergences`,
      { params }
    );
  }

  exportUrl(engineType: string, engineKey: string, jobId: string, format: 'json' | 'csv'): string {
    return `${this.base(engineType, engineKey)}/${encodeURIComponent(jobId)}/report?format=${format}`;
  }
}
