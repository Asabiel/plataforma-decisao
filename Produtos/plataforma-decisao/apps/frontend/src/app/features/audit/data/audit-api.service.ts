import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { PagedResult } from '../../experiments/models/experiment.model';
import { AuditDetailDto, AuditFilterParams, AuditSummaryDto } from '../models/audit.model';

@Injectable({ providedIn: 'root' })
export class AuditApiService {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = '/api/v1/audit/decisions';

  search(filter: AuditFilterParams): Observable<PagedResult<AuditSummaryDto>> {
    let params = new HttpParams()
      .set('page', filter.page ?? 0)
      .set('size', filter.size ?? 20);
    if (filter.engineType) params = params.set('engineType', filter.engineType);
    if (filter.engineKey) params = params.set('engineKey', filter.engineKey);
    if (filter.ruleVersion != null) params = params.set('ruleVersion', filter.ruleVersion);
    if (filter.variant) params = params.set('variant', filter.variant);
    if (filter.correlationId) params = params.set('correlationId', filter.correlationId);
    if (filter.matched === 'true' || filter.matched === 'false') {
      params = params.set('matched', filter.matched);
    }
    if (filter.from) params = params.set('from', filter.from);
    if (filter.to) params = params.set('to', filter.to);
    return this.http.get<PagedResult<AuditSummaryDto>>(this.baseUrl, { params });
  }

  getDetail(decisionId: string): Observable<AuditDetailDto> {
    return this.http.get<AuditDetailDto>(`${this.baseUrl}/${encodeURIComponent(decisionId)}`);
  }
}
