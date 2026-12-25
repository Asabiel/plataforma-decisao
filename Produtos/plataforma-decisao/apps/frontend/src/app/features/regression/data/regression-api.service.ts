import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { PagedResponse } from '../../engines/models/engine.model';
import {
  ImportScenariosResultDto,
  RegressionEngineType,
  SaveTestScenarioRequest,
  TestScenarioDto,
  TestSuiteRunDto,
} from '../models/regression.model';

@Injectable({ providedIn: 'root' })
export class RegressionApiService {
  private readonly http = inject(HttpClient);

  private baseUrl(engineType: RegressionEngineType, engineKey: string): string {
    const segment = engineType === 'APACHE_KIE_DMN' ? 'kie-engines' : 'engines';
    return `/api/v1/${segment}/${encodeURIComponent(engineKey)}/scenarios`;
  }

  list(engineType: RegressionEngineType, engineKey: string, page = 0, size = 50): Observable<PagedResponse<TestScenarioDto>> {
    const params = new HttpParams().set('page', page).set('size', size);
    return this.http.get<PagedResponse<TestScenarioDto>>(this.baseUrl(engineType, engineKey), { params });
  }

  create(engineType: RegressionEngineType, engineKey: string, req: SaveTestScenarioRequest): Observable<TestScenarioDto> {
    return this.http.post<TestScenarioDto>(this.baseUrl(engineType, engineKey), req);
  }

  update(engineType: RegressionEngineType, engineKey: string, id: string, req: SaveTestScenarioRequest): Observable<TestScenarioDto> {
    return this.http.put<TestScenarioDto>(`${this.baseUrl(engineType, engineKey)}/${encodeURIComponent(id)}`, req);
  }

  remove(engineType: RegressionEngineType, engineKey: string, id: string): Observable<void> {
    return this.http.delete<void>(`${this.baseUrl(engineType, engineKey)}/${encodeURIComponent(id)}`);
  }

  importFile(engineType: RegressionEngineType, engineKey: string, file: File): Observable<ImportScenariosResultDto> {
    const formData = new FormData();
    formData.append('file', file);
    return this.http.post<ImportScenariosResultDto>(`${this.baseUrl(engineType, engineKey)}/import`, formData);
  }

  exportUrl(engineType: RegressionEngineType, engineKey: string, format: 'json' | 'csv'): string {
    return `${this.baseUrl(engineType, engineKey)}/export?format=${format}`;
  }

  run(engineType: RegressionEngineType, engineKey: string, target: 'DRAFT' | 'PUBLISHED' = 'DRAFT', versionNumber?: number | null): Observable<TestSuiteRunDto> {
    return this.http.post<TestSuiteRunDto>(`${this.baseUrl(engineType, engineKey)}/run`, {
      target,
      versionNumber: versionNumber ?? null,
    });
  }

  listRuns(engineType: RegressionEngineType, engineKey: string, page = 0, size = 10): Observable<PagedResponse<TestSuiteRunDto>> {
    const params = new HttpParams().set('page', page).set('size', size);
    return this.http.get<PagedResponse<TestSuiteRunDto>>(`${this.baseUrl(engineType, engineKey)}/runs`, { params });
  }
}
