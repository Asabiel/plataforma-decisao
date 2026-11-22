import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { SimulateKieDmnRequest, SimulateKieDmnResponse } from '../models/kie-dmn-sandbox.model';

@Injectable({ providedIn: 'root' })
export class KieDmnSandboxApiService {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = '/api/v1/kie-engines';

  simulate(engineKey: string, payload: SimulateKieDmnRequest): Observable<SimulateKieDmnResponse> {
    return this.http.post<SimulateKieDmnResponse>(
      `${this.baseUrl}/${encodeURIComponent(engineKey)}/simulate`,
      payload
    );
  }
}
