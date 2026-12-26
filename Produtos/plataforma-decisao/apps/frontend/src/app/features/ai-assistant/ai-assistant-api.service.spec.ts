import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { AiAssistantApiService } from './ai-assistant-api.service';

describe('AiAssistantApiService', () => {
  let api: AiAssistantApiService;
  let ctrl: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    api = TestBed.inject(AiAssistantApiService);
    ctrl = TestBed.inject(HttpTestingController);
  });

  afterEach(() => ctrl.verify());

  it('calls generateDraft and runCounterfactual for NATIVE and APACHE_KIE_DMN', () => {
    api.generateDraft('NATIVE', 'credito', 'prompt').subscribe();
    ctrl.expectOne('/api/v1/engines/credito/ai/generate-draft').flush({});

    api.generateDraft('APACHE_KIE_DMN', 'credito-dmn', 'prompt').subscribe();
    ctrl.expectOne('/api/v1/kie-engines/credito-dmn/ai/generate-draft').flush({});

    api.runCounterfactual('NATIVE', 'credito', {
      target: 'DRAFT', input: {}, targetOutputField: 'd', desiredOutputValue: 'A', mutableFields: [],
    }).subscribe();
    ctrl.expectOne('/api/v1/engines/credito/sandbox/counterfactual').flush({});

    api.runCounterfactual('APACHE_KIE_DMN', 'credito-dmn', {
      target: 'DRAFT', input: {}, targetOutputField: 'd', desiredOutputValue: 'A', mutableFields: [],
    }).subscribe();
    ctrl.expectOne('/api/v1/kie-engines/credito-dmn/sandbox/counterfactual').flush({});

    api.generateScenarios('NATIVE', 'credito', 'prompt', 3).subscribe();
    ctrl.expectOne('/api/v1/engines/credito/ai/generate-scenarios').flush({ scenarios: [] });
    api.generateScenarios('APACHE_KIE_DMN', 'credito-dmn', 'prompt').subscribe();
    ctrl.expectOne('/api/v1/kie-engines/credito-dmn/ai/generate-scenarios').flush({ scenarios: [] });
    api.listAudit('credito', 0, 10).subscribe();
    ctrl.expectOne('/api/v1/ai/audit?engineKey=credito&page=0&size=10').flush([]);
    api.listAudit().subscribe();
    ctrl.expectOne('/api/v1/ai/audit?page=0&size=20').flush([]);
  });
});
