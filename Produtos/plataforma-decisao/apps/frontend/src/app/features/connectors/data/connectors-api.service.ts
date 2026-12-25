import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { PagedResponse } from '../../engines/models/engine.model';
import { ConnectorDto, ConnectorTestResultDto, UpsertConnectorRequest } from '../models/connector.model';

@Injectable({ providedIn: 'root' })
export class ConnectorsApiService {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = '/api/v1/connectors';

  list(search?: string): Observable<PagedResponse<ConnectorDto>> {
    let params = new HttpParams().set('page', '0').set('size', '50');
    if (search && search.trim().length > 0) {
      params = params.set('search', search.trim());
    }
    return this.http.get<PagedResponse<ConnectorDto>>(this.baseUrl, { params });
  }

  create(payload: UpsertConnectorRequest): Observable<ConnectorDto> {
    return this.http.post<ConnectorDto>(this.baseUrl, payload);
  }

  update(connectorKey: string, payload: UpsertConnectorRequest): Observable<ConnectorDto> {
    return this.http.put<ConnectorDto>(`${this.baseUrl}/${encodeURIComponent(connectorKey)}`, payload);
  }

  remove(connectorKey: string): Observable<void> {
    return this.http.delete<void>(`${this.baseUrl}/${encodeURIComponent(connectorKey)}`);
  }

  test(connectorKey: string, sampleInput: Record<string, unknown>): Observable<ConnectorTestResultDto> {
    return this.http.post<ConnectorTestResultDto>(
      `${this.baseUrl}/${encodeURIComponent(connectorKey)}/test`,
      { sampleInput },
    );
  }
}
