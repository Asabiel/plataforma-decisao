import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

export interface MlFieldSchema {
  name: string;
  dataType: string;
  required: boolean;
}

export interface MlModel {
  id: string;
  tenantId: string;
  modelKey: string;
  name: string;
  description: string;
  format: 'PMML' | 'ONNX';
  status: 'ACTIVE' | 'DEPRECATED';
  latestVersion: number;
  createdBy: string;
  createdAt: string;
  updatedAt: string;
}

export interface MlModelVersion {
  id: string;
  modelKey: string;
  versionNumber: number;
  format: 'PMML' | 'ONNX';
  checksumSha256: string;
  sizeBytes: number;
  inputSchema: MlFieldSchema[];
  outputSchema: MlFieldSchema[];
  algorithmName: string;
  releaseNotes: string;
  uploadedBy: string;
  uploadedAt: string;
}

export interface CreateMlModelRequest {
  modelKey: string;
  name: string;
  description?: string;
  format: 'PMML' | 'ONNX';
}

export interface MlModelBinding {
  bindingId: string;
  modelKey: string;
  modelVersion: number;
  format: 'PMML' | 'ONNX';
  inputMapping: Record<string, string>;
  outputMapping: Record<string, string>;
  enabled: boolean;
  failClosed: boolean;
}

@Injectable({ providedIn: 'root' })
export class MlModelsApiService {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = '/api/v1/ml-models';

  list(): Observable<MlModel[]> {
    return this.http.get<MlModel[]>(this.baseUrl);
  }

  get(modelKey: string): Observable<MlModel> {
    return this.http.get<MlModel>(`${this.baseUrl}/${encodeURIComponent(modelKey)}`);
  }

  create(req: CreateMlModelRequest): Observable<MlModel> {
    return this.http.post<MlModel>(this.baseUrl, req);
  }

  listVersions(modelKey: string): Observable<MlModelVersion[]> {
    return this.http.get<MlModelVersion[]>(`${this.baseUrl}/${encodeURIComponent(modelKey)}/versions`);
  }

  uploadVersion(modelKey: string, file: File, releaseNotes = ''): Observable<MlModelVersion> {
    const form = new FormData();
    form.append('file', file);
    return this.http.post<MlModelVersion>(
      `${this.baseUrl}/${encodeURIComponent(modelKey)}/versions?releaseNotes=${encodeURIComponent(releaseNotes)}`,
      form,
    );
  }

  deprecate(modelKey: string): Observable<MlModel> {
    return this.http.delete<MlModel>(`${this.baseUrl}/${encodeURIComponent(modelKey)}`);
  }

  getBindings(engineType: 'NATIVE' | 'APACHE_KIE_DMN', engineKey: string): Observable<MlModelBinding[]> {
    const base = engineType === 'APACHE_KIE_DMN' ? 'kie-engines' : 'engines';
    return this.http.get<MlModelBinding[]>(`/api/v1/${base}/${encodeURIComponent(engineKey)}/ml-bindings`);
  }

  saveBindings(
    engineType: 'NATIVE' | 'APACHE_KIE_DMN',
    engineKey: string,
    bindings: MlModelBinding[],
  ): Observable<MlModelBinding[]> {
    const base = engineType === 'APACHE_KIE_DMN' ? 'kie-engines' : 'engines';
    return this.http.put<MlModelBinding[]>(`/api/v1/${base}/${encodeURIComponent(engineKey)}/ml-bindings`, { bindings });
  }
}
