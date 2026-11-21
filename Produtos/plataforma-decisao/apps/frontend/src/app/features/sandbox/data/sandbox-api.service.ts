import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { SimulationRequest, SimulationResponse } from '../models/sandbox.model';

@Injectable({ providedIn: 'root' })
export class SandboxApiService {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = '/api/v1/engines';

  simulate(engineKey: string, request: SimulationRequest): Observable<SimulationResponse> {
    return this.http.post<SimulationResponse>(
      `${this.baseUrl}/${encodeURIComponent(engineKey)}/simulate`,
      request
    );
  }
}
