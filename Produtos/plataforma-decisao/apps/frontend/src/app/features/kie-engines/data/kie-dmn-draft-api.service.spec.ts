import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideZonelessChangeDetection } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { KieDmnDraftResponse } from '../models/kie-dmn-draft.model';
import { KieDmnDraftApiService } from './kie-dmn-draft-api.service';

describe('KieDmnDraftApiService', () => {
  let service: KieDmnDraftApiService;
  let controller: HttpTestingController;

  const sample: KieDmnDraftResponse = {
    id: 'draft-1',
    engineKey: 'credito-dmn',
    dmnXml: '<definitions/>',
    modelSummary: {
      modelNamespace: 'https://plataforma-decisao.local/dmn/credito-dmn',
      modelName: 'CreditoPF',
      decisionNames: ['Classificacao'],
      inputDataNames: ['score'],
    },
    xmlSizeBytes: 14,
    basedOnVersion: null,
    version: 0,
    updatedBy: 'portal-analyst',
    createdAt: '2026-11-21T22:00:00Z',
    updatedAt: '2026-11-21T22:00:00Z',
  };

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideZonelessChangeDetection(), provideHttpClient(), provideHttpClientTesting()],
    });
    service = TestBed.inject(KieDmnDraftApiService);
    controller = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    controller.verify();
  });

  it('deve consultar getDraft codificando engineKey e enviar PUT com e sem X-Actor-Id', () => {
    let loaded: KieDmnDraftResponse | undefined;
    service.getDraft('credito dmn').subscribe((res) => {
      loaded = res;
    });
    const getReq = controller.expectOne('/api/v1/kie-engines/credito%20dmn/draft');
    expect(getReq.request.method).toBe('GET');
    getReq.flush(sample);
    expect(loaded).toEqual(sample);

    service.saveDraft('credito-dmn', { dmnXml: '<definitions/>', version: null }, '  ana.dmn  ').subscribe();
    const putWithActor = controller.expectOne('/api/v1/kie-engines/credito-dmn/draft');
    expect(putWithActor.request.method).toBe('PUT');
    expect(putWithActor.request.headers.get('X-Actor-Id')).toBe('ana.dmn');
    putWithActor.flush(sample);

    service.saveDraft('credito-dmn', { dmnXml: '<definitions/>', version: 0 }, '   ').subscribe();
    const putWithoutActor = controller.expectOne('/api/v1/kie-engines/credito-dmn/draft');
    expect(putWithoutActor.request.headers.has('X-Actor-Id')).toBe(false);
    putWithoutActor.flush({ ...sample, version: 1 });
  });
});
