import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideZonelessChangeDetection } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { EngineResponse } from '../../engines/models/engine.model';
import { SimulationResponse } from '../models/sandbox.model';
import { SandboxStore } from './sandbox.store';

describe('SandboxStore', () => {
  let store: SandboxStore;
  let controller: HttpTestingController;

  const sampleEngine: EngineResponse = {
    id: 'eng-1',
    engineKey: 'elegibilidade-credito',
    name: 'Elegibilidade',
    description: null,
    inputFields: [{ name: 'idade', type: 'NUMBER', required: true, description: null }],
    outputFields: [{ name: 'aprovado', type: 'BOOLEAN', description: null }],
    latestPublishedVersion: 2,
    version: 0,
    createdAt: '2026-11-20T19:00:00Z',
    updatedAt: '2026-11-20T19:00:00Z',
  };

  const sampleResponse: SimulationResponse = {
    engineKey: 'elegibilidade-credito',
    target: 'DRAFT',
    ruleVersion: null,
    matched: true,
    fallbackApplied: false,
    appliedRuleId: 'regra-1',
    appliedRuleDescription: 'VIP',
    output: { aprovado: true },
    evaluatedRules: [],
    evaluationTimeMs: 1.2,
  };

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideZonelessChangeDetection(), provideHttpClient(), provideHttpClientTesting()],
    });
    store = TestBed.inject(SandboxStore);
    controller = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    controller.verify();
  });

  it('deve iniciar com signals limpos e canSimulate false antes de carregar motor', () => {
    expect(store.engine()).toBeNull();
    expect(store.target()).toBe('DRAFT');
    expect(store.versionNumber()).toBeNull();
    expect(store.inputMode()).toBe('FORM');
    expect(store.loadingEngine()).toBe(false);
    expect(store.running()).toBe(false);
    expect(store.result()).toBeNull();
    expect(store.error()).toBeNull();
    expect(store.canSimulate()).toBe(false);
  });

  it('deve carregar motor, gerenciar target PUBLISHED/DRAFT, simular e preservar estado em erro', async () => {
    const loadPromise = store.loadEngine('elegibilidade-credito', 'PUBLISHED', 2);
    expect(store.loadingEngine()).toBe(true);
    expect(store.target()).toBe('PUBLISHED');
    expect(store.versionNumber()).toBe(2);
    expect(store.canSimulate()).toBe(false);

    controller.expectOne('/api/v1/engines/elegibilidade-credito').flush(sampleEngine);
    await loadPromise;

    expect(store.loadingEngine()).toBe(false);
    expect(store.engine()).toEqual(sampleEngine);
    expect(store.canSimulate()).toBe(true);

    // Simula em PUBLISHED enviando versionNumber
    const simPubPromise = store.simulate('elegibilidade-credito', { idade: 30 });
    expect(store.running()).toBe(true);
    expect(store.canSimulate()).toBe(false);

    const pubReq = controller.expectOne('/api/v1/engines/elegibilidade-credito/simulate');
    expect(pubReq.request.body).toEqual({
      target: 'PUBLISHED',
      versionNumber: 2,
      input: { idade: 30 },
    });
    pubReq.flush({ ...sampleResponse, target: 'PUBLISHED', ruleVersion: 2 });
    await simPubPromise;

    expect(store.running()).toBe(false);
    expect(store.result()?.ruleVersion).toBe(2);

    // Troca para DRAFT limpa versionNumber, error e result
    store.setTarget('DRAFT');
    expect(store.target()).toBe('DRAFT');
    expect(store.versionNumber()).toBeNull();
    expect(store.result()).toBeNull();
    expect(store.error()).toBeNull();

    // Erro 422 preserva motor e popula ProblemDetail
    const failPromise = store.simulate('elegibilidade-credito', {});
    const failReq = controller.expectOne('/api/v1/engines/elegibilidade-credito/simulate');
    expect(failReq.request.body.versionNumber).toBeNull();
    failReq.flush(
      {
        title: 'Payload inválido',
        status: 422,
        detail: 'Campo obrigatório ausente.',
        code: 'INVALID_EVALUATION_INPUT',
      },
      { status: 422, statusText: 'Unprocessable Content' }
    );
    expect(await failPromise).toBeNull();
    expect(store.running()).toBe(false);
    expect(store.error()?.code).toBe('INVALID_EVALUATION_INPUT');

    // Nova chamada limpa error imediatamente
    store.setInputMode('JSON');
    expect(store.inputMode()).toBe('JSON');
    const retryPromise = store.simulate('elegibilidade-credito', { idade: 20 });
    expect(store.error()).toBeNull();
    controller.expectOne('/api/v1/engines/elegibilidade-credito/simulate').flush(sampleResponse);
    await retryPromise;
    expect(store.result()).toEqual(sampleResponse);

    // Recarregar motor com falha limpa engine, result e inputMode
    const reloadFailPromise = store.loadEngine('motor-inexistente');
    expect(store.result()).toBeNull();
    expect(store.inputMode()).toBe('FORM');
    controller
      .expectOne('/api/v1/engines/motor-inexistente')
      .flush(
        { title: 'Não encontrado', status: 404, detail: 'Ausente.', code: 'ENGINE_NOT_FOUND' },
        { status: 404, statusText: 'Not Found' }
      );
    await reloadFailPromise;

    expect(store.loadingEngine()).toBe(false);
    expect(store.engine()).toBeNull();
    expect(store.error()?.code).toBe('ENGINE_NOT_FOUND');

    store.clearError();
    expect(store.error()).toBeNull();
  });
});
