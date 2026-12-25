import { Injectable, inject, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { ProblemDetail, normalizeHttpError } from '../../core/models/problem-detail.model';
import { AiAssistantApiService, AiDraftSuggestion, CounterfactualHttpRequest, CounterfactualResult } from './ai-assistant-api.service';

@Injectable({ providedIn: 'root' })
export class AiAssistantStore {
  private readonly api = inject(AiAssistantApiService);

  readonly suggestion = signal<AiDraftSuggestion | null>(null);
  readonly counterfactual = signal<CounterfactualResult | null>(null);
  readonly loading = signal(false);
  readonly error = signal<ProblemDetail | null>(null);

  async generateDraft(engineType: 'NATIVE' | 'APACHE_KIE_DMN', engineKey: string, prompt: string): Promise<AiDraftSuggestion | null> {
    this.loading.set(true);
    this.error.set(null);
    try {
      const res = await firstValueFrom(this.api.generateDraft(engineType, engineKey, prompt));
      this.suggestion.set(res);
      return res;
    } catch (err) {
      this.error.set(normalizeHttpError(err));
      return null;
    } finally {
      this.loading.set(false);
    }
  }

  async runCounterfactual(engineType: 'NATIVE' | 'APACHE_KIE_DMN', engineKey: string, req: CounterfactualHttpRequest): Promise<CounterfactualResult | null> {
    this.loading.set(true);
    this.error.set(null);
    try {
      const res = await firstValueFrom(this.api.runCounterfactual(engineType, engineKey, req));
      this.counterfactual.set(res);
      return res;
    } catch (err) {
      this.error.set(normalizeHttpError(err));
      return null;
    } finally {
      this.loading.set(false);
    }
  }
}
