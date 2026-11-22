import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideZonelessChangeDetection } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { SimulateKieDmnResponse } from '../models/kie-dmn-sandbox.model';
import { KieDmnSandboxApiService } from './kie-dmn-sandbox-api.service';

describe('KieDmnSandboxApiService', () => {
  let service: KieDmnSandboxApiService;
  let controller: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideZonelessChangeDetection(), provideHttpClient(), provideHttpClientTesting()],
    });
    service = TestBed.inject(KieDmnSandboxApiService);
    controller = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    controller.verify();
  });

  it('deve enviar POST para /api/v1/kie-engines/{key}/simulate codificando engineKey', () => {
    let received: SimulateKieDmnResponse | undefined;

    service
      .simulate('credito/dmn', {
        target: 'DRAFT',
        versionNumber: null,
        input: { score: 780 },
        decisionNames: ['Classificacao'],
      })
      .subscribe((res) => {
        received = res;
      });

    const req = controller.expectOne('/api/v1/kie-engines/credito%2Fdmn/simulate');
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toEqual({
      target: 'DRAFT',
      versionNumber: null,
      input: { score: 780 },
      decisionNames: ['Classificacao'],
    });

    const mockResponse: SimulateKieDmnResponse = {
      engineKey: 'credito/dmn',
      target: 'DRAFT',
      ruleVersion: null,
      modelNamespace: 'urn:dmn:test',
      modelName: 'CreditoPF',
      hasErrors: false,
      evaluationTimeMs: 1.5,
      outputs: { Classificacao: 'APROVADO' },
      decisions: [
        {
          decisionId: '_d1',
          decisionName: 'Classificacao',
          status: 'SUCCEEDED',
          result: 'APROVADO',
          messages: [],
        },
      ],
      messages: [],
    };
    req.flush(mockResponse);

    expect(received).toEqual(mockResponse);
  });
});
