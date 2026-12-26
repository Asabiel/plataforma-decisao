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

export interface SuggestedScenario {
  name: string;
  description: string;
  input: Record<string, unknown>;
  expectedOutput: Record<string, unknown>;
}

export interface AiScenarioSuggestion {
  auditId: string;
  engineType: string;
  engineKey: string;
  modelUsed: string;
  latencyMs: number;
  promptSanitized: string;
  redactedPiiCount: number;
  scenarios: SuggestedScenario[];
}

export interface AiAuthoringAuditRecord {
  id: string;
  tenantId: string;
  engineType: string;
  engineKey: string;
  actionType: string;
  actorId: string;
  modelUsed: string;
  promptHashSha256: string;
  sanitizedPromptPreview: string;
  redactedPiiCount: number;
  validationPassed: boolean;
  latencyMs: number;
  status: string;
  createdAt: string;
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

  generateScenarios(
    engineType: 'NATIVE' | 'APACHE_KIE_DMN',
    engineKey: string,
    prompt: string,
    count = 5,
  ): Observable<AiScenarioSuggestion> {
    const base = engineType === 'APACHE_KIE_DMN' ? 'kie-engines' : 'engines';
    return this.http.post<AiScenarioSuggestion>(
      `/api/v1/${base}/${encodeURIComponent(engineKey)}/ai/generate-scenarios`,
      { prompt, count },
    );
  }

  listAudit(engineKey = '', page = 0, size = 20): Observable<AiAuthoringAuditRecord[]> {
    const qs = engineKey ? `?engineKey=${encodeURIComponent(engineKey)}&page=${page}&size=${size}` : `?page=${page}&size=${size}`;
    return this.http.get<AiAuthoringAuditRecord[]>(`/api/v1/ai/audit${qs}`);
  }
}
