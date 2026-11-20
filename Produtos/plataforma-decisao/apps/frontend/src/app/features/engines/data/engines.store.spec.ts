import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideZonelessChangeDetection } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { EngineResponse } from '../models/engine.model';
import { EnginesStore } from './engines.store';

describe('EnginesStore', () => {
  let store: EnginesStore;
  let controller: HttpTestingController;

  const sampleEngine: EngineResponse = {
    id: 'id-1',
    engineKey: 'elegibilidade-credito',
    name: 'Elegibilidade de Crédito',
    description: 'Avalia crédito',
    inputFields: [{ name: 'idade', type: 'NUMBER', required: true, description: null }],
    outputFields: [{ name: 'aprovado', type: 'BOOLEAN', description: null }],
    latestPublishedVersion: null,
    version: 0,
    createdAt: '2026-11-20T17:15:00Z',
    updatedAt: '2026-11-20T17:15:00Z',
  };

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideZonelessChangeDetection(), provideHttpClient(), provideHttpClientTesting()],
    });
    store = TestBed.inject(EnginesStore);
    controller = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    controller.verify();
  });

  it('CT-11: deve sinalizar isEmpty como true quando listagem retornar vazia sem erro', async () => {
    const promise = store.loadEngines();
    expect(store.loading()).toBe(true);

    const req = controller.expectOne((r) => r.url === '/api/v1/engines');
    req.flush({ items: [], page: 0, size: 20, totalElements: 0, totalPages: 0 });
    await promise;

    expect(store.loading()).toBe(false);
    expect(store.isEmpty()).toBe(true);
    expect(store.error()).toBeNull();
  });

  it('CT-02: deve carregar motores paginados e atualizar computeds de navegação', async () => {
    const promise = store.loadEngines({ page: 1, size: 1 });

    const req = controller.expectOne((r) => r.url === '/api/v1/engines' && r.params.get('page') === '1');
    req.flush({
      items: [
        {
          id: 'id-2',
          engineKey: 'alerta-fraude',
          name: 'Alerta de Fraude',
          description: null,
          inputFieldCount: 2,
          outputFieldCount: 1,
          latestPublishedVersion: 2,
          version: 1,
          createdAt: '2026-11-20T17:15:00Z',
          updatedAt: '2026-11-20T17:15:00Z',
        },
      ],
      page: 1,
      size: 1,
      totalElements: 3,
      totalPages: 3,
    });
    await promise;

    expect(store.engines()).toHaveLength(1);
    expect(store.hasPreviousPage()).toBe(true);
    expect(store.hasNextPage()).toBe(true);
    expect(store.isEmpty()).toBe(false);
  });

  it('CT-11: deve capturar ProblemDetail ao falhar createEngine retornando null', async () => {
    const promise = store.createEngine({
      engineKey: 'elegibilidade-credito',
      name: 'Elegibilidade de Crédito',
      description: null,
      inputFields: sampleEngine.inputFields,
      outputFields: sampleEngine.outputFields,
    });
    expect(store.saving()).toBe(true);

    const req = controller.expectOne('/api/v1/engines');
    req.flush(
      {
        title: 'Conflito de cadastro de motor',
        status: 409,
        detail: 'Já existe motor com engineKey elegibilidade-credito.',
        code: 'RN-001',
        errors: [{ field: 'engineKey', message: 'Duplicado' }],
      },
      { status: 409, statusText: 'Conflict' }
    );

    const result = await promise;
    expect(result).toBeNull();
    expect(store.saving()).toBe(false);
    expect(store.error()?.code).toBe('RN-001');
  });

  it('CT-03: deve carregar detalhes por chave e atualizar motor com sucesso', async () => {
    const getPromise = store.loadEngineByKey('elegibilidade-credito');
    controller.expectOne('/api/v1/engines/elegibilidade-credito').flush(sampleEngine);
    expect(await getPromise).toEqual(sampleEngine);

    const updatedPayload = { ...sampleEngine, name: 'Elegibilidade PF', version: 1 };
    const updatePromise = store.updateEngine('elegibilidade-credito', {
      name: 'Elegibilidade PF',
      description: sampleEngine.description,
      inputFields: sampleEngine.inputFields,
      outputFields: sampleEngine.outputFields,
      version: 0,
    });
    controller.expectOne('/api/v1/engines/elegibilidade-credito').flush(updatedPayload);

    const updated = await updatePromise;
    expect(updated?.version).toBe(1);
    expect(store.selectedEngine()?.name).toBe('Elegibilidade PF');
  });
});
