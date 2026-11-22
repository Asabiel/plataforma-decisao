import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideZonelessChangeDetection } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { KieDmnDraftResponse } from '../models/kie-dmn-draft.model';
import { KieEngineResponse } from '../models/kie-engine.model';
import { KieDmnDraftStore } from './kie-dmn-draft.store';

describe('KieDmnDraftStore', () => {
  let store: KieDmnDraftStore;
  let controller: HttpTestingController;

  const sampleEngine: KieEngineResponse = {
    id: 'kie-1',
    engineKey: 'credito-dmn',
    engineType: 'APACHE_KIE_DMN',
    name: 'Crédito DMN',
    description: null,
    modelNamespace: 'https://plataforma-decisao.local/dmn/credito-dmn',
    modelName: 'CreditoPF',
    latestPublishedVersion: null,
    version: 0,
    createdAt: '2026-11-21T19:00:00Z',
    updatedAt: '2026-11-21T19:00:00Z',
  };

  const sampleDraft: KieDmnDraftResponse = {
    id: 'draft-1',
    engineKey: 'credito-dmn',
    dmnXml: '<definitions/>',
    modelSummary: {
      modelNamespace: sampleEngine.modelNamespace,
      modelName: 'CreditoPF',
      decisionNames: ['Classificacao'],
      inputDataNames: ['score'],
    },
    xmlSizeBytes: 14,
    basedOnVersion: null,
    version: 0,
    updatedBy: 'ana',
    createdAt: '2026-11-21T22:00:00Z',
    updatedAt: '2026-11-21T22:00:00Z',
  };

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideZonelessChangeDetection(), provideHttpClient(), provideHttpClientTesting()],
    });
    store = TestBed.inject(KieDmnDraftStore);
    controller = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    controller.verify();
  });

  it('deve iniciar com signals limpos, tratar 404 KIE_DRAFT_NOT_FOUND e recarregar limpando estado anterior', async () => {
    expect(store.engine()).toBeNull();
    expect(store.draft()).toBeNull();
    expect(store.loading()).toBe(false);
    expect(store.saving()).toBe(false);
    expect(store.error()).toBeNull();
    expect(store.isEmpty()).toBe(false);

    // Carrega rascunho existente primeiro
    const loadDraftPromise = store.loadContext('credito-dmn');
    expect(store.loading()).toBe(true);
    controller.expectOne('/api/v1/kie-engines/credito-dmn').flush(sampleEngine);
    await Promise.resolve();
    await Promise.resolve();
    controller.expectOne('/api/v1/kie-engines/credito-dmn/draft').flush(sampleDraft);
    await loadDraftPromise;

    expect(store.loading()).toBe(false);
    expect(store.engine()).toEqual(sampleEngine);
    expect(store.draft()).toEqual(sampleDraft);
    expect(store.isEmpty()).toBe(false);

    // Injeta erro anterior e inicia novo loadContext: deve limpar erro/rascunho imediatamente
    store.setClientError({ type: 'about:blank', title: 'Prévio', status: 400, detail: 'Prévio' });
    const loadEmptyPromise = store.loadContext('credito-dmn');
    expect(store.loading()).toBe(true);
    expect(store.error()).toBeNull();
    expect(store.draft()).toBeNull();
    expect(store.isEmpty()).toBe(false);

    controller.expectOne('/api/v1/kie-engines/credito-dmn').flush(sampleEngine);
    await Promise.resolve();
    await Promise.resolve();

    controller
      .expectOne('/api/v1/kie-engines/credito-dmn/draft')
      .flush(
        { title: 'Ausente', status: 404, detail: 'Sem rascunho', code: 'KIE_DRAFT_NOT_FOUND' },
        { status: 404, statusText: 'Not Found' }
      );
    await loadEmptyPromise;

    expect(store.loading()).toBe(false);
    expect(store.draft()).toBeNull();
    expect(store.isEmpty()).toBe(true);
    expect(store.error()).toBeNull();
  });

  it('deve distinguir 404 KIE_DRAFT_NOT_FOUND de outros erros 404/400/500 e salvar limpando isEmpty', async () => {
    // 1. Motor ausente (404) deve limpar engine e loading
    const seedOk = store.loadOptionalDraft('credito-dmn');
    controller.expectOne('/api/v1/kie-engines/credito-dmn/draft').flush(sampleDraft);
    await seedOk;

    const missingEnginePromise = store.loadContext('ausente');
    expect(store.draft()).toBeNull();
    controller
      .expectOne('/api/v1/kie-engines/ausente')
      .flush(
        { title: 'Não encontrado', status: 404, detail: 'Ausente', code: 'KIE_ENGINE_NOT_FOUND' },
        { status: 404, statusText: 'Not Found' }
      );
    await missingEnginePromise;
    expect(store.loading()).toBe(false);
    expect(store.engine()).toBeNull();
    expect(store.error()?.code).toBe('KIE_ENGINE_NOT_FOUND');
    expect(store.isEmpty()).toBe(false);

    // 2. HTTP 404 mas código diferente (KIE_ENGINE_NOT_FOUND) NÃO deve marcar isEmpty=true
    const other404Promise = store.loadContext('credito-dmn');
    controller.expectOne('/api/v1/kie-engines/credito-dmn').flush(sampleEngine);
    await Promise.resolve();
    await Promise.resolve();
    controller
      .expectOne('/api/v1/kie-engines/credito-dmn/draft')
      .flush(
        { title: 'Motor ausente', status: 404, detail: 'Motor', code: 'KIE_ENGINE_NOT_FOUND' },
        { status: 404, statusText: 'Not Found' }
      );
    await other404Promise;
    expect(store.error()?.code).toBe('KIE_ENGINE_NOT_FOUND');
    expect(store.isEmpty()).toBe(false);

    // 3. HTTP 400 mesmo com código KIE_DRAFT_NOT_FOUND NÃO deve marcar isEmpty=true
    const wrongStatusPromise = store.loadContext('credito-dmn');
    controller.expectOne('/api/v1/kie-engines/credito-dmn').flush(sampleEngine);
    await Promise.resolve();
    await Promise.resolve();
    controller
      .expectOne('/api/v1/kie-engines/credito-dmn/draft')
      .flush(
        { title: 'Status errado', status: 400, detail: 'Bad Request', code: 'KIE_DRAFT_NOT_FOUND' },
        { status: 400, statusText: 'Bad Request' }
      );
    await wrongStatusPromise;
    expect(store.error()?.status).toBe(400);
    expect(store.isEmpty()).toBe(false);

    // 4. Salvar partindo de estado vazio (isEmpty=true) e erro prévio
    const emptyCtx = store.loadContext('credito-dmn');
    controller.expectOne('/api/v1/kie-engines/credito-dmn').flush(sampleEngine);
    await Promise.resolve();
    await Promise.resolve();
    controller
      .expectOne('/api/v1/kie-engines/credito-dmn/draft')
      .flush({ status: 404, code: 'KIE_DRAFT_NOT_FOUND', detail: 'Sem' }, { status: 404, statusText: 'Not Found' });
    await emptyCtx;
    expect(store.isEmpty()).toBe(true);

    store.setClientError({ type: 'about:blank', title: 'Anterior', status: 400, detail: 'Erro' });
    const saveOk = store.saveDraft('credito-dmn', { dmnXml: '<definitions/>', version: null }, 'operador-1');
    expect(store.saving()).toBe(true);
    expect(store.error()).toBeNull();
    const putReq = controller.expectOne('/api/v1/kie-engines/credito-dmn/draft');
    expect(putReq.request.headers.get('X-Actor-Id')).toBe('operador-1');
    putReq.flush(sampleDraft);

    expect(await saveOk).toEqual(sampleDraft);
    expect(store.saving()).toBe(false);
    expect(store.draft()).toEqual(sampleDraft);
    expect(store.isEmpty()).toBe(false);

    // 5. Erro ao salvar retorna null e desliga saving
    const saveFail = store.saveDraft('credito-dmn', { dmnXml: '<bad/>', version: 0 });
    expect(store.saving()).toBe(true);
    controller
      .expectOne('/api/v1/kie-engines/credito-dmn/draft')
      .flush(
        { title: 'Inválido', status: 422, detail: 'Erro DMN', code: 'INVALID_DMN_MODEL' },
        { status: 422, statusText: 'Unprocessable' }
      );
    expect(await saveFail).toBeNull();
    expect(store.saving()).toBe(false);
    expect(store.error()?.code).toBe('INVALID_DMN_MODEL');
  });

  it('deve suportar loadOptionalDraft em todos os caminhos e reset completo dos signals', async () => {
    // Marca empty previamente para garantir que sucesso de loadOptionalDraft limpa _draftNotFound
    const optNotFound = store.loadOptionalDraft('credito-dmn');
    controller
      .expectOne('/api/v1/kie-engines/credito-dmn/draft')
      .flush({ status: 404, code: 'KIE_DRAFT_NOT_FOUND', detail: 'Ausente' }, { status: 404, statusText: 'Not Found' });
    expect(await optNotFound).toBeNull();
    expect(store.draft()).toBeNull();
    expect(store.isEmpty()).toBe(true);

    const optOk = store.loadOptionalDraft('credito-dmn');
    expect(store.isEmpty()).toBe(false);
    controller.expectOne('/api/v1/kie-engines/credito-dmn/draft').flush(sampleDraft);
    expect(await optOk).toEqual(sampleDraft);
    expect(store.draft()).toEqual(sampleDraft);
    expect(store.isEmpty()).toBe(false);

    // 404 sem código KIE_DRAFT_NOT_FOUND ou status 500 limpa draft e mantém isEmpty false
    const optOther404 = store.loadOptionalDraft('credito-dmn');
    controller
      .expectOne('/api/v1/kie-engines/credito-dmn/draft')
      .flush({ status: 404, code: 'KIE_ENGINE_NOT_FOUND', detail: 'Outro' }, { status: 404, statusText: 'Not Found' });
    expect(await optOther404).toBeNull();
    expect(store.draft()).toBeNull();
    expect(store.isEmpty()).toBe(false);

    const optWrongStatus = store.loadOptionalDraft('credito-dmn');
    controller
      .expectOne('/api/v1/kie-engines/credito-dmn/draft')
      .flush({ status: 400, code: 'KIE_DRAFT_NOT_FOUND', detail: 'Bad' }, { status: 400, statusText: 'Bad' });
    expect(await optWrongStatus).toBeNull();
    expect(store.isEmpty()).toBe(false);

    const optErr = store.loadOptionalDraft('credito-dmn');
    controller
      .expectOne('/api/v1/kie-engines/credito-dmn/draft')
      .flush({ status: 500, detail: 'Erro' }, { status: 500, statusText: 'Error' });
    expect(await optErr).toBeNull();
    expect(store.draft()).toBeNull();

    // Popula tudo e valida reset()
    const ctxEmpty = store.loadContext('credito-dmn');
    controller.expectOne('/api/v1/kie-engines/credito-dmn').flush(sampleEngine);
    await Promise.resolve();
    await Promise.resolve();
    controller
      .expectOne('/api/v1/kie-engines/credito-dmn/draft')
      .flush({ status: 404, code: 'KIE_DRAFT_NOT_FOUND', detail: 'Ausente' }, { status: 404, statusText: 'Not Found' });
    await ctxEmpty;

    store.setClientError({ type: 'about:blank', title: 'Erro cliente', status: 400, detail: 'Grande' });
    expect(store.error()?.detail).toBe('Grande');
    store.clearError();
    expect(store.error()).toBeNull();

    store.setClientError({ type: 'about:blank', title: 'Erro 2', status: 400, detail: 'E2' });
    store.reset();
    expect(store.engine()).toBeNull();
    expect(store.draft()).toBeNull();
    expect(store.loading()).toBe(false);
    expect(store.saving()).toBe(false);
    expect(store.error()).toBeNull();
    expect(store.isEmpty()).toBe(false);
  });
});
