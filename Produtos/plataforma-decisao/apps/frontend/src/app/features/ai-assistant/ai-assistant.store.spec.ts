import { HttpErrorResponse } from '@angular/common/http';
import { TestBed } from '@angular/core/testing';
import { of, throwError } from 'rxjs';
import { AiAssistantApiService } from './ai-assistant-api.service';
import { AiAssistantStore } from './ai-assistant.store';

describe('AiAssistantStore', () => {
  let api: Record<string, ReturnType<typeof vi.fn>>;
  let store: AiAssistantStore;

  beforeEach(() => {
    api = {
      generateDraft: vi.fn().mockReturnValue(of({ validationPassed: true, redactedPiiCount: 1 })),
      runCounterfactual: vi.fn().mockReturnValue(of({ achieved: true, iterationsExecuted: 4, changes: [] })),
    };
    TestBed.configureTestingModule({ providers: [{ provide: AiAssistantApiService, useValue: api }] });
    store = TestBed.inject(AiAssistantStore);
  });

  it('generates drafts, computes counterfactuals and captures errors', async () => {
    const err = new HttpErrorResponse({ status: 429, error: { detail: 'Rate limit' } });

    api['generateDraft'].mockReturnValueOnce(throwError(() => err));
    expect(await store.generateDraft('NATIVE', 'c', 'p')).toBeNull();
    expect(store.error()?.detail).toBe('Rate limit');
    expect(store.loading()).toBe(false);

    const draft = await store.generateDraft('NATIVE', 'c', 'p');
    expect(draft?.validationPassed).toBe(true);
    expect(store.suggestion()).toEqual(draft);
    expect(store.error()).toBeNull();
    expect(store.loading()).toBe(false);

    api['runCounterfactual'].mockReturnValueOnce(throwError(() => err));
    expect(await store.runCounterfactual('NATIVE', 'c', {
      target: 'DRAFT', input: {}, targetOutputField: 'd', desiredOutputValue: 'A', mutableFields: [],
    })).toBeNull();
    expect(store.error()?.detail).toBe('Rate limit');
    expect(store.loading()).toBe(false);

    const cf = await store.runCounterfactual('NATIVE', 'c', {
      target: 'DRAFT', input: {}, targetOutputField: 'd', desiredOutputValue: 'A', mutableFields: [],
    });
    expect(cf?.achieved).toBe(true);
    expect(store.counterfactual()).toEqual(cf);
    expect(store.error()).toBeNull();
    expect(store.loading()).toBe(false);
  });
});
