import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideZonelessChangeDetection } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { KieEngineResponse } from '../models/kie-engine.model';
import { KieEnginesStore } from './kie-engines.store';

describe('KieEnginesStore', () => {
  let store: KieEnginesStore;
  let controller: HttpTestingController;

  const sampleEngine: KieEngineResponse = {
    id: 'kie-id-1',
    engineKey: 'credito-dmn',
    engineType: 'APACHE_KIE_DMN',
    name: 'Avaliação de Crédito DMN',
    description: 'Motor DMN com DRD.',
    modelNamespace: 'https://plataforma-decisao.local/dmn/credito-dmn',
    modelName: 'CreditoPF',
    latestPublishedVersion: null,
    version: 0,
    createdAt: '2026-11-21T19:00:00Z',
    updatedAt: '2026-11-21T19:00:00Z',
  };

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideZonelessChangeDetection(), provideHttpClient(), provideHttpClientTesting()],
    });
    store = TestBed.inject(KieEnginesStore);
    controller = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    controller.verify();
  });

  it('deve iniciar em estado padrão e indicar isEmpty quando catálogo DMN estiver vazio sem erro', async () => {
    expect(store.sort()).toBe('createdAt,desc');
    expect(store.search()).toBe('');
    expect(store.loading()).toBe(false);
    expect(store.saving()).toBe(false);
    expect(store.hasPreviousPage()).toBe(false);
    expect(store.hasNextPage()).toBe(false);

    const promise = store.loadEngines();
    expect(store.loading()).toBe(true);

    const req = controller.expectOne((r) => r.url === '/api/v1/kie-engines');
    req.flush({ items: [], page: 0, size: 20, totalElements: 0, totalPages: 0 });
    await promise;

    expect(store.loading()).toBe(false);
    expect(store.isEmpty()).toBe(true);
    expect(store.error()).toBeNull();
  });

  it('deve carregar motores DMN paginados, preservar filtros e calcular navegação de páginas', async () => {
    const promise = store.loadEngines({ page: 1, size: 5, sort: 'name,asc', search: 'fraude' });

    const req = controller.expectOne(
      (r) =>
        r.url === '/api/v1/kie-engines' &&
        r.params.get('page') === '1' &&
        r.params.get('size') === '5' &&
        r.params.get('sort') === 'name,asc' &&
        r.params.get('search') === 'fraude'
    );
    req.flush({
      items: [sampleEngine],
      page: 1,
      size: 5,
      totalElements: 12,
      totalPages: 3,
    });
    await promise;

    expect(store.engines()).toHaveLength(1);
    expect(store.page()).toBe(1);
    expect(store.size()).toBe(5);
    expect(store.totalElements()).toBe(12);
    expect(store.totalPages()).toBe(3);
    expect(store.hasPreviousPage()).toBe(true);
    expect(store.hasNextPage()).toBe(true);
    expect(store.isEmpty()).toBe(false);

    const refresh = store.loadEngines();
    const refreshReq = controller.expectOne(
      (r) =>
        r.url === '/api/v1/kie-engines' &&
        r.params.get('page') === '1' &&
        r.params.get('size') === '5' &&
        r.params.get('sort') === 'name,asc' &&
        r.params.get('search') === 'fraude'
    );
    refreshReq.flush({ items: [], page: 2, size: 5, totalElements: 12, totalPages: 3 });
    await refresh;
    expect(store.hasNextPage()).toBe(false);
  });

  it('deve capturar erro na listagem, manter isEmpty false e limpar via clearError', async () => {
    const promise = store.loadEngines({ search: 'credito' });
    controller
      .expectOne((r) => r.url === '/api/v1/kie-engines')
      .flush({ title: 'Erro', status: 500, detail: 'Falha.' }, { status: 500, statusText: 'Internal Server Error' });
    await promise;

    expect(store.loading()).toBe(false);
    expect(store.error()?.status).toBe(500);
    expect(store.isEmpty()).toBe(false);

    store.clearError();
    expect(store.error()).toBeNull();
  });

  it('deve tratar conflito 409 em createEngine e atualizar selectedEngine em sucesso', async () => {
    const failed = store.createEngine({
      engineKey: 'credito-dmn',
      name: 'Avaliação de Crédito DMN',
      description: null,
      modelNamespace: sampleEngine.modelNamespace,
      modelName: sampleEngine.modelName,
    });
    expect(store.saving()).toBe(true);
    controller.expectOne('/api/v1/kie-engines').flush(
      {
        title: 'Conflito',
        status: 409,
        detail: 'Chave duplicada.',
        code: 'KIE_ENGINE_ALREADY_EXISTS',
      },
      { status: 409, statusText: 'Conflict' }
    );
    expect(await failed).toBeNull();
    expect(store.saving()).toBe(false);
    expect(store.error()?.code).toBe('KIE_ENGINE_ALREADY_EXISTS');

    const ok = store.createEngine({
      engineKey: 'credito-dmn',
      name: 'Avaliação de Crédito DMN',
      description: sampleEngine.description,
      modelNamespace: sampleEngine.modelNamespace,
      modelName: sampleEngine.modelName,
    });
    expect(store.error()).toBeNull();
    controller.expectOne('/api/v1/kie-engines').flush(sampleEngine);

    expect(await ok).toEqual(sampleEngine);
    expect(store.selectedEngine()).toEqual(sampleEngine);
    expect(store.saving()).toBe(false);
  });

  it('deve carregar detalhes, atualizar metadados, tratar 404/409 e limpar seleção', async () => {
    const getOk = store.loadEngineByKey('credito-dmn');
    expect(store.loading()).toBe(true);
    controller.expectOne('/api/v1/kie-engines/credito-dmn').flush(sampleEngine);
    expect(await getOk).toEqual(sampleEngine);
    expect(store.loading()).toBe(false);

    const updatedRecord = { ...sampleEngine, name: 'Crédito DMN v2', version: 1 };
    const putOk = store.updateEngine('credito-dmn', {
      name: 'Crédito DMN v2',
      description: null,
      modelNamespace: sampleEngine.modelNamespace,
      modelName: 'CreditoPFV2',
      version: 0,
    });
    expect(store.saving()).toBe(true);
    controller.expectOne('/api/v1/kie-engines/credito-dmn').flush(updatedRecord);
    expect(await putOk).toEqual(updatedRecord);
    expect(store.selectedEngine()?.version).toBe(1);
    expect(store.saving()).toBe(false);

    const putFail = store.updateEngine('credito-dmn', {
      name: 'Stale',
      description: null,
      modelNamespace: sampleEngine.modelNamespace,
      modelName: 'CreditoPF',
      version: 0,
    });
    expect(store.error()).toBeNull();
    controller.expectOne('/api/v1/kie-engines/credito-dmn').flush(
      { title: 'Conflito', status: 409, detail: 'Versão obsoleta', code: 'KIE_ENGINE_CONCURRENCY_CONFLICT' },
      { status: 409, statusText: 'Conflict' }
    );
    expect(await putFail).toBeNull();
    expect(store.error()?.code).toBe('KIE_ENGINE_CONCURRENCY_CONFLICT');
    expect(store.saving()).toBe(false);

    const notFound = store.loadEngineByKey('ausente-dmn');
    controller.expectOne('/api/v1/kie-engines/ausente-dmn').flush(
      { title: 'Não encontrado', status: 404, detail: 'Ausente', code: 'KIE_ENGINE_NOT_FOUND' },
      { status: 404, statusText: 'Not Found' }
    );
    expect(await notFound).toBeNull();
    expect(store.selectedEngine()).toBeNull();
    expect(store.error()?.code).toBe('KIE_ENGINE_NOT_FOUND');

    store.resetSelectedEngine();
    expect(store.selectedEngine()).toBeNull();
  });
});
