import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { RuleDraftResponse, SaveRuleDraftRequest } from '../models/rule-draft.model';

@Injectable({ providedIn: 'root' })
export class RulesDraftApiService {
  private readonly http = inject(HttpClient);

  getByEngineKey(engineKey: string): Observable<RuleDraftResponse> {
    return this.http.get<RuleDraftResponse>(
      `/api/v1/engines/${encodeURIComponent(engineKey)}/draft`
    );
  }

  save(engineKey: string, payload: SaveRuleDraftRequest): Observable<RuleDraftResponse> {
    return this.http.put<RuleDraftResponse>(
      `/api/v1/engines/${encodeURIComponent(engineKey)}/draft`,
      payload
    );
  }
}
