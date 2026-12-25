import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { PagedResponse } from '../../engines/models/engine.model';
import { ChangeRequestDto, ChangeRequestStatus } from '../models/change-request.model';

@Injectable({ providedIn: 'root' })
export class ChangeRequestsApiService {
  private readonly http = inject(HttpClient);
  private readonly base = '/api/v1/change-requests';

  list(status?: ChangeRequestStatus | null, page = 0, size = 20): Observable<PagedResponse<ChangeRequestDto>> {
    let params = new HttpParams().set('page', page).set('size', size);
    if (status) {
      params = params.set('status', status);
    }
    return this.http.get<PagedResponse<ChangeRequestDto>>(this.base, { params });
  }

  getById(id: string): Observable<ChangeRequestDto> {
    return this.http.get<ChangeRequestDto>(`${this.base}/${encodeURIComponent(id)}`);
  }

  approve(id: string, comment?: string): Observable<ChangeRequestDto> {
    return this.http.post<ChangeRequestDto>(`${this.base}/${encodeURIComponent(id)}/approve`, {
      comment: comment?.trim() || null,
    });
  }

  reject(id: string, reason: string): Observable<ChangeRequestDto> {
    return this.http.post<ChangeRequestDto>(`${this.base}/${encodeURIComponent(id)}/reject`, {
      reason: reason.trim(),
    });
  }

  cancel(id: string): Observable<ChangeRequestDto> {
    return this.http.post<ChangeRequestDto>(`${this.base}/${encodeURIComponent(id)}/cancel`, {});
  }
}
