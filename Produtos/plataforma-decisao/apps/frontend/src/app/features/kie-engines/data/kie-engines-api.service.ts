import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import {
  CreateKieEngineRequest,
  KieEngineResponse,
  KieEngineSummaryResponse,
  ListKieEnginesParams,
  PagedResponse,
  UpdateKieEngineRequest,
} from '../models/kie-engine.model';

@Injectable({ providedIn: 'root' })
export class KieEnginesApiService {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = '/api/v1/kie-engines';

  list(params: ListKieEnginesParams = {}): Observable<PagedResponse<KieEngineSummaryResponse>> {
    let httpParams = new HttpParams()
      .set('page', String(params.page ?? 0))
      .set('size', String(params.size ?? 20))
      .set('sort', params.sort ?? 'createdAt,desc');

    const trimmedSearch = params.search?.trim();
    if (trimmedSearch && trimmedSearch.length > 0) {
      httpParams = httpParams.set('search', trimmedSearch);
    }

    return this.http.get<PagedResponse<KieEngineSummaryResponse>>(this.baseUrl, { params: httpParams });
  }

  getByKey(engineKey: string): Observable<KieEngineResponse> {
    return this.http.get<KieEngineResponse>(`${this.baseUrl}/${encodeURIComponent(engineKey)}`);
  }

  create(payload: CreateKieEngineRequest): Observable<KieEngineResponse> {
    return this.http.post<KieEngineResponse>(this.baseUrl, payload);
  }

  update(engineKey: string, payload: UpdateKieEngineRequest): Observable<KieEngineResponse> {
    return this.http.put<KieEngineResponse>(`${this.baseUrl}/${encodeURIComponent(engineKey)}`, payload);
  }
}
