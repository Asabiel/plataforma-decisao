import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

export interface AiDraftSuggestion {
  auditId: string;
  engineType: string;
  engineKey: string;
  modelUsed: string;
  latencyMs: number;
  promptSanitized: string;
  redactedPiiCount: number;
  validationPassed: boolean;
  validationIssues: string[];
  suggestedNativeRules: Record<string, unknown> | null;
  suggestedDmnXml: string | null;
  explanation: string;
}

export interface CounterfactualChange {
  fieldName: string;
  originalValue: unknown;
  suggestedValue: unknown;
  normalizedDelta: number;
}

export interface CounterfactualResult {
  achieved: boolean;
  iterationsExecuted: number;
  originalOutputValue: unknown;
  achievedOutputValue: unknown;
  changes: CounterfactualChange[];
  summary: string;
}

export interface CounterfactualHttpRequest {
  target: 'DRAFT' | 'PUBLISHED';
  versionNumber?: number;
  input: Record<string, unknown>;
  targetOutputField: string;
  desiredOutputValue: unknown;
  mutableFields: Array<{
    fieldName: string;
    fieldType: 'NUMBER' | 'BOOLEAN' | 'STRING' | 'LIST';
    minValue?: number;
    maxValue?: number;
    step?: number;
    allowedValues?: unknown[];
  }>;
  maxIterations?: number;
  maxFieldsToChange?: number;
}

@Injectable({ providedIn: 'root' })
export class AiAssistantApiService {
  private readonly http = inject(HttpClient);

  generateDraft(engineType: 'NATIVE' | 'APACHE_KIE_DMN', engineKey: string, prompt: string): Observable<AiDraftSuggestion> {
    const base = engineType === 'APACHE_KIE_DMN' ? 'kie-engines' : 'engines';
    return this.http.post<AiDraftSuggestion>(`/api/v1/${base}/${encodeURIComponent(engineKey)}/ai/generate-draft`, { prompt });
  }

  runCounterfactual(engineType: 'NATIVE' | 'APACHE_KIE_DMN', engineKey: string, req: CounterfactualHttpRequest): Observable<CounterfactualResult> {
    const base = engineType === 'APACHE_KIE_DMN' ? 'kie-engines' : 'engines';
    return this.http.post<CounterfactualResult>(`/api/v1/${base}/${encodeURIComponent(engineKey)}/sandbox/counterfactual`, req);
  }
}
