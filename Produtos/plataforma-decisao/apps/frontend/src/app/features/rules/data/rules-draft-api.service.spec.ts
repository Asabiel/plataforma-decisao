import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideZonelessChangeDetection } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { RuleDraftResponse, SaveRuleDraftRequest } from '../models/rule-draft.model';
import { RulesDraftApiService } from './rules-draft-api.service';

describe('RulesDraftApiService', () => {
  let service: RulesDraftApiService;
  let controller: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideZonelessChangeDetection(), provideHttpClient(), provideHttpClientTesting()],
    });
    service = TestBed.inject(RulesDraftApiService);
    controller = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    controller.verify();
  });

  it('deve consultar e salvar rascunho em /api/v1/engines/{engineKey}/draft', () => {
    const sampleResponse: RuleDraftResponse = {
      id: 'd1',
      engineKey: 'elegibilidade-credito',
      ruleType: 'DECISION_TABLE',
      hitPolicy: 'PRIORITY',
      rules: [],
      defaultOutput: { aprovado: false },
      basedOnVersion: null,
      version: 0,
      updatedBy: 'analista',
      createdAt: '2026-11-20T19:00:00Z',
      updatedAt: '2026-11-20T19:00:00Z',
    };

    service.getByEngineKey('elegibilidade-credito').subscribe((res) => {
      expect(res).toEqual(sampleResponse);
    });
    const getReq = controller.expectOne('/api/v1/engines/elegibilidade-credito/draft');
    expect(getReq.request.method).toBe('GET');
    getReq.flush(sampleResponse);

    const savePayload: SaveRuleDraftRequest = {
      ruleType: 'DECISION_TABLE',
      hitPolicy: 'FIRST',
      rules: [],
      defaultOutput: { aprovado: false },
      version: 0,
    };

    service.save('elegibilidade-credito', savePayload).subscribe((res) => {
      expect(res.version).toBe(1);
    });
    const putReq = controller.expectOne('/api/v1/engines/elegibilidade-credito/draft');
    expect(putReq.request.method).toBe('PUT');
    expect(putReq.request.body).toEqual(savePayload);
    putReq.flush({ ...sampleResponse, version: 1 });
  });
});
