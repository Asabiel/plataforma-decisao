import { HttpClient, HttpHeaders } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { KieDmnDraftResponse, SaveKieDmnDraftRequest } from '../models/kie-dmn-draft.model';
import { StaticAnalysisReportResponse } from '../../../shared/ui/static-analysis-panel/static-analysis-panel.component';

@Injectable({ providedIn: 'root' })
export class KieDmnDraftApiService {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = '/api/v1/kie-engines';

  getDraft(engineKey: string): Observable<KieDmnDraftResponse> {
    return this.http.get<KieDmnDraftResponse>(`${this.baseUrl}/${encodeURIComponent(engineKey)}/draft`);
  }

  saveDraft(
    engineKey: string,
    payload: SaveKieDmnDraftRequest,
    actorId?: string
  ): Observable<KieDmnDraftResponse> {
    const trimmedActor = actorId?.trim();
    const headers = trimmedActor && trimmedActor.length > 0 ? new HttpHeaders({ 'X-Actor-Id': trimmedActor }) : undefined;

    return this.http.put<KieDmnDraftResponse>(
      `${this.baseUrl}/${encodeURIComponent(engineKey)}/draft`,
      payload,
      headers ? { headers } : undefined
    );
  }

  analyzeDraft(
    engineKey: string,
    dmnXmlOverride?: string | null
  ): Observable<StaticAnalysisReportResponse> {
    return this.http.post<StaticAnalysisReportResponse>(
      `${this.baseUrl}/${encodeURIComponent(engineKey)}/draft/analyze`,
      dmnXmlOverride ? { dmnXmlOverride } : {}
    );
  }
}
