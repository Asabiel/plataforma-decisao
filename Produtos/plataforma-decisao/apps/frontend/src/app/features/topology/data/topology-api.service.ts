import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import {
  EngineTopologyResponse,
  TopologyFilterParams,
  TopologyResponse,
} from '../models/topology.model';

@Injectable({ providedIn: 'root' })
export class TopologyApiService {
  private readonly http = inject(HttpClient);

  getTopology(filters: TopologyFilterParams = {}): Observable<TopologyResponse> {
    let params = new HttpParams();
    const engineKey = filters.engineKey?.trim();
    if (engineKey) {
      params = params.set('engineKey', engineKey);
    }
    if (filters.engineType) {
      params = params.set('engineType', filters.engineType);
    }
    if (filters.status) {
      params = params.set('status', filters.status);
    }
    if (filters.syncStatus) {
      params = params.set('syncStatus', filters.syncStatus);
    }
    return this.http.get<TopologyResponse>('/api/v1/topology', { params });
  }

  getEngineInstances(engineKey: string): Observable<EngineTopologyResponse> {
    return this.http.get<EngineTopologyResponse>(
      `/api/v1/engines/${encodeURIComponent(engineKey)}/instances`
    );
  }

  getKieEngineInstances(engineKey: string): Observable<EngineTopologyResponse> {
    return this.http.get<EngineTopologyResponse>(
      `/api/v1/kie-engines/${encodeURIComponent(engineKey)}/instances`
    );
  }
}
