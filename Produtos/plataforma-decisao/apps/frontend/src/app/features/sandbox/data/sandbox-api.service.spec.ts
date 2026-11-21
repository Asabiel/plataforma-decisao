import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideZonelessChangeDetection } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { SandboxApiService } from './sandbox-api.service';

describe('SandboxApiService', () => {
  let service: SandboxApiService;
  let controller: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideZonelessChangeDetection(), provideHttpClient(), provideHttpClientTesting()],
    });
    service = TestBed.inject(SandboxApiService);
    controller = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    controller.verify();
  });

  it('deve enviar POST /api/v1/engines/{engineKey}/simulate com target, versionNumber e input', () => {
    let result: unknown;
    service
      .simulate('elegibilidade credito', {
        target: 'PUBLISHED',
        versionNumber: 2,
        input: { idade: 28 },
      })
      .subscribe((res) => {
        result = res;
      });

    const req = controller.expectOne('/api/v1/engines/elegibilidade%20credito/simulate');
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toEqual({
      target: 'PUBLISHED',
      versionNumber: 2,
      input: { idade: 28 },
    });

    const mockResponse = {
      engineKey: 'elegibilidade-credito',
      target: 'PUBLISHED',
      ruleVersion: 2,
      matched: true,
      fallbackApplied: false,
      appliedRuleId: 'r1',
      appliedRuleDescription: null,
      output: { aprovado: true },
      evaluatedRules: [],
      evaluationTimeMs: 0.45,
    };
    req.flush(mockResponse);
    expect(result).toEqual(mockResponse);
  });
});
