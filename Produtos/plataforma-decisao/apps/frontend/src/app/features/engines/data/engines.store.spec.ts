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

  it('CT-11: deve iniciar com estado padrão consistente e sinalizar isEmpty quando vazio sem erro', async () => {
    expect(store.sort()).toBe('createdAt,desc');
    expect(store.search()).toBe('');
    expect(store.loading()).toBe(false);
    expect(store.saving()).toBe(false);
    expect(store.hasPreviousPage()).toBe(false);
    expect(store.hasNextPage()).toBe(false);

    const promise = store.loadEngines();
    expect(store.loading()).toBe(true);

    const req = controller.expectOne((r) => r.url === '/api/v1/engines');
    req.flush({ items: [], page: 0, size: 20, totalElements: 0, totalPages: 0 });
    await promise;

    expect(store.loading()).toBe(false);
    expect(store.isEmpty()).toBe(true);
    expect(store.error()).toBeNull();
  });

  it('CT-02: deve carregar motores paginados, preservar filtros e atualizar limites de paginação', async () => {
    const promise = store.loadEngines({ page: 1, size: 5, sort: 'name,asc', search: 'fraude' });

    const req = controller.expectOne(
      (r) =>
        r.url === '/api/v1/engines' &&
        r.params.get('page') === '1' &&
        r.params.get('size') === '5' &&
        r.params.get('sort') === 'name,asc' &&
        r.params.get('search') === 'fraude'
    );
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
      page: 2,
      size: 5,
      totalElements: 12,
      totalPages: 3,
    });
    await promise;

    expect(store.engines()).toHaveLength(1);
    expect(store.page()).toBe(2);
    expect(store.size()).toBe(5);
    expect(store.totalElements()).toBe(12);
    expect(store.sort()).toBe('name,asc');
    expect(store.search()).toBe('fraude');
    expect(store.hasPreviousPage()).toBe(true);
    expect(store.hasNextPage()).toBe(false);
    expect(store.isEmpty()).toBe(false);

    const refreshPromise = store.loadEngines();
    const refreshReq = controller.expectOne(
      (r) =>
        r.url === '/api/v1/engines' &&
        r.params.get('page') === '2' &&
        r.params.get('size') === '5' &&
        r.params.get('sort') === 'name,asc' &&
        r.params.get('search') === 'fraude'
    );
    refreshReq.flush({ items: [], page: 2, size: 5, totalElements: 12, totalPages: 3 });
    await refreshPromise;
  });

  it('CT-11: deve capturar erro na listagem, manter isEmpty false e limpar erro via clearError', async () => {
    const promise = store.loadEngines({ search: 'credito' });
    expect(store.loading()).toBe(true);

    const req = controller.expectOne((r) => r.url === '/api/v1/engines');
    req.flush(
      { title: 'Erro interno', status: 500, detail: 'Falha no banco.' },
      { status: 500, statusText: 'Internal Server Error' }
    );
    await promise;

    expect(store.loading()).toBe(false);
    expect(store.error()?.status).toBe(500);
    expect(store.isEmpty()).toBe(false);

    store.clearError();
    expect(store.error()).toBeNull();
  });

  it('CT-11: deve capturar ProblemDetail ao falhar createEngine retornando null e publicar sucesso', async () => {
    const failedPromise = store.createEngine({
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

    expect(await failedPromise).toBeNull();
    expect(store.saving()).toBe(false);
    expect(store.error()?.code).toBe('RN-001');

    const okPromise = store.createEngine({
      engineKey: 'elegibilidade-credito',
      name: 'Elegibilidade de Crédito',
      description: 'Avalia crédito',
      inputFields: sampleEngine.inputFields,
      outputFields: sampleEngine.outputFields,
    });
    expect(store.error()).toBeNull();
    expect(store.saving()).toBe(true);
    controller.expectOne('/api/v1/engines').flush(sampleEngine);

    const created = await okPromise;
    expect(created).toEqual(sampleEngine);
    expect(store.selectedEngine()).toEqual(sampleEngine);
    expect(store.saving()).toBe(false);
  });

  it('CT-03 / CT-12: deve carregar detalhes, tratar falha em loadEngineByKey/updateEngine e resetar seleção', async () => {
    const getPromise = store.loadEngineByKey('elegibilidade-credito');
    expect(store.loading()).toBe(true);
    controller.expectOne('/api/v1/engines/elegibilidade-credito').flush(sampleEngine);
    expect(await getPromise).toEqual(sampleEngine);
    expect(store.loading()).toBe(false);

    const updatedPayload = { ...sampleEngine, name: 'Elegibilidade PF', version: 1 };
    const updatePromise = store.updateEngine('elegibilidade-credito', {
      name: 'Elegibilidade PF',
      description: sampleEngine.description,
      inputFields: sampleEngine.inputFields,
      outputFields: sampleEngine.outputFields,
      version: 0,
    });
    expect(store.saving()).toBe(true);
    controller.expectOne('/api/v1/engines/elegibilidade-credito').flush(updatedPayload);

    const updated = await updatePromise;
    expect(updated?.version).toBe(1);
    expect(store.selectedEngine()?.name).toBe('Elegibilidade PF');
    expect(store.saving()).toBe(false);

    const failedUpdatePromise = store.updateEngine('elegibilidade-credito', {
      name: 'Elegibilidade PF',
      description: sampleEngine.description,
      inputFields: sampleEngine.inputFields,
      outputFields: sampleEngine.outputFields,
      version: 0,
    });
    expect(store.error()).toBeNull();
    controller
      .expectOne('/api/v1/engines/elegibilidade-credito')
      .flush(
        { title: 'Conflito', status: 409, detail: 'Versão obsoleta.', code: 'OPTIMISTIC_LOCK_CONFLICT' },
        { status: 409, statusText: 'Conflict' }
      );
    expect(await failedUpdatePromise).toBeNull();
    expect(store.error()?.code).toBe('OPTIMISTIC_LOCK_CONFLICT');
    expect(store.saving()).toBe(false);

    const notFoundPromise = store.loadEngineByKey('inexistente');
    expect(store.error()).toBeNull();
    controller
      .expectOne('/api/v1/engines/inexistente')
      .flush(
        { title: 'Não encontrado', status: 404, detail: 'Ausente.', code: 'ENGINE_NOT_FOUND' },
        { status: 404, statusText: 'Not Found' }
      );
    expect(await notFoundPromise).toBeNull();
    expect(store.selectedEngine()).toBeNull();
    expect(store.error()?.code).toBe('ENGINE_NOT_FOUND');

    store.clearError();
    expect(store.error()).toBeNull();

    // Recarrega e testa resetSelectedEngine
    const reloadPromise = store.loadEngineByKey('elegibilidade-credito');
    controller.expectOne('/api/v1/engines/elegibilidade-credito').flush(sampleEngine);
    await reloadPromise;
    expect(store.selectedEngine()).not.toBeNull();
    store.resetSelectedEngine();
    expect(store.selectedEngine()).toBeNull();
  });
});
