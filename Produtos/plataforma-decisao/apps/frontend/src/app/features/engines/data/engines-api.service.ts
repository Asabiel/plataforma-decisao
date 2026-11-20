import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import {
  CreateEngineRequest,
  EngineResponse,
  EngineSummaryResponse,
  ListEnginesParams,
  PagedResponse,
  UpdateEngineRequest,
} from '../models/engine.model';

@Injectable({ providedIn: 'root' })
export class EnginesApiService {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = '/api/v1/engines';

  list(params: ListEnginesParams = {}): Observable<PagedResponse<EngineSummaryResponse>> {
    let httpParams = new HttpParams()
      .set('page', String(params.page ?? 0))
      .set('size', String(params.size ?? 20))
      .set('sort', params.sort ?? 'createdAt,desc');

    const trimmedSearch = params.search?.trim();
    if (trimmedSearch && trimmedSearch.length > 0) {
      httpParams = httpParams.set('search', trimmedSearch);
    }

    return this.http.get<PagedResponse<EngineSummaryResponse>>(this.baseUrl, { params: httpParams });
  }

  getByKey(engineKey: string): Observable<EngineResponse> {
    return this.http.get<EngineResponse>(`${this.baseUrl}/${encodeURIComponent(engineKey)}`);
  }

  create(payload: CreateEngineRequest): Observable<EngineResponse> {
    return this.http.post<EngineResponse>(this.baseUrl, payload);
  }

  update(engineKey: string, payload: UpdateEngineRequest): Observable<EngineResponse> {
    return this.http.put<EngineResponse>(`${this.baseUrl}/${encodeURIComponent(engineKey)}`, payload);
  }
}
