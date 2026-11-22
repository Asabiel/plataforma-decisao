import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideZonelessChangeDetection } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { KieDmnDraftResponse } from '../models/kie-dmn-draft.model';
import { SimulateKieDmnResponse } from '../models/kie-dmn-sandbox.model';
import { KieEngineResponse } from '../models/kie-engine.model';
import { KieDmnSandboxStore } from './kie-dmn-sandbox.store';

describe('KieDmnSandboxStore', () => {
  let store: KieDmnSandboxStore;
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
      decisionNames: ['FaixaRisco', 'Classificacao'],
      inputDataNames: ['score'],
    },
    xmlSizeBytes: 14,
    basedOnVersion: null,
    version: 0,
    updatedBy: 'ana',
    createdAt: '2026-11-21T22:00:00Z',
    updatedAt: '2026-11-21T22:00:00Z',
  };

  const sampleResult: SimulateKieDmnResponse = {
    engineKey: 'credito-dmn',
    target: 'DRAFT',
    ruleVersion: null,
    modelNamespace: sampleEngine.modelNamespace,
    modelName: 'CreditoPF',
    hasErrors: false,
    evaluationTimeMs: 2.1,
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

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideZonelessChangeDetection(), provideHttpClient(), provideHttpClientTesting()],
    });
    store = TestBed.inject(KieDmnSandboxStore);
    controller = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    controller.verify();
  });

  it('deve carregar motor e rascunho tratando 404 KIE_DRAFT_NOT_FOUND e controlando canSimulate', async () => {
    expect(store.loading()).toBe(false);
    expect(store.simulating()).toBe(false);
    expect(store.hasDraft()).toBe(false);
    expect(store.canSimulate()).toBe(false);
    expect(store.target()).toBe('DRAFT');
    expect(store.versionNumber()).toBeNull();
    expect(store.inputMode()).toBe('FORM');

    // Carrega PUBLISHED com versão 2 e rascunho presente
    const loadOk = store.loadContext('credito-dmn', 'PUBLISHED', 2);
    expect(store.loading()).toBe(true);
    expect(store.canSimulate()).toBe(false);
    expect(store.target()).toBe('PUBLISHED');
    expect(store.versionNumber()).toBe(2);

    controller.expectOne('/api/v1/kie-engines/credito-dmn').flush(sampleEngine);
    await Promise.resolve();
    await Promise.resolve();
    controller.expectOne('/api/v1/kie-engines/credito-dmn/draft').flush(sampleDraft);
    await loadOk;

    expect(store.loading()).toBe(false);
    expect(store.engine()).toEqual(sampleEngine);
    expect(store.draft()).toEqual(sampleDraft);
    expect(store.hasDraft()).toBe(true);
    expect(store.canSimulate()).toBe(true);
    expect(store.error()).toBeNull();

    // Executa simulação para popular _result antes de recarregar
    const seedSim = store.simulate('credito-dmn', {
      target: 'DRAFT',
      versionNumber: null,
      input: { score: 800 },
      decisionNames: [],
    });
    controller.expectOne('/api/v1/kie-engines/credito-dmn/simulate').flush(sampleResult);
    await seedSim;
    expect(store.result()).toEqual(sampleResult);

    // Simula erro anterior antes de loadContext -> deve limpar erro/resultado/rascunho imediatamente
    store.setTarget('PUBLISHED');
    store.setVersionNumber(9);
    const loadDraftErrThenReload = store.loadContext('credito-dmn', 'DRAFT', 9);
    expect(store.loading()).toBe(true);
    expect(store.canSimulate()).toBe(false); // loading=true mesmo com engine prévio!
    expect(store.error()).toBeNull();
    expect(store.result()).toBeNull();
    expect(store.draft()).toBeNull();
    expect(store.target()).toBe('DRAFT');
    expect(store.versionNumber()).toBeNull();
    controller.expectOne('/api/v1/kie-engines/credito-dmn').flush(sampleEngine);
    await Promise.resolve();
    await Promise.resolve();
    controller
      .expectOne('/api/v1/kie-engines/credito-dmn/draft')
      .flush({ status: 404, code: 'KIE_DRAFT_NOT_FOUND', detail: 'Ausente' }, { status: 404, statusText: 'Not Found' });
    await loadDraftErrThenReload;

    expect(store.hasDraft()).toBe(false);
    expect(store.error()).toBeNull();
    expect(store.canSimulate()).toBe(true);
  });

  it('deve capturar erro ao carregar motor ausente ou falha 500/404 não esperada de rascunho', async () => {
    // Pré-popula para validar limpeza ao falhar
    const okCtx = store.loadContext('credito-dmn');
    controller.expectOne('/api/v1/kie-engines/credito-dmn').flush(sampleEngine);
    await Promise.resolve();
    await Promise.resolve();
    controller.expectOne('/api/v1/kie-engines/credito-dmn/draft').flush(sampleDraft);
    await okCtx;

    const missingEngine = store.loadContext('ausente');
    controller
      .expectOne('/api/v1/kie-engines/ausente')
      .flush({ status: 404, code: 'KIE_ENGINE_NOT_FOUND', detail: 'Motor ausente' }, { status: 404, statusText: 'Not Found' });
    await missingEngine;

    expect(store.engine()).toBeNull();
    expect(store.draft()).toBeNull();
    expect(store.error()?.code).toBe('KIE_ENGINE_NOT_FOUND');
    expect(store.loading()).toBe(false);

    // 404 com código diferente de KIE_DRAFT_NOT_FOUND ou status 500 registra erro
    const draftErr = store.loadContext('credito-dmn');
    controller.expectOne('/api/v1/kie-engines/credito-dmn').flush(sampleEngine);
    await Promise.resolve();
    await Promise.resolve();
    controller
      .expectOne('/api/v1/kie-engines/credito-dmn/draft')
      .flush({ status: 500, detail: 'Erro banco' }, { status: 500, statusText: 'Server Error' });
    await draftErr;
    expect(store.error()?.status).toBe(500);
    expect(store.draft()).toBeNull();

    // Status != 404 mesmo com code KIE_DRAFT_NOT_FOUND também deve registrar erro
    const wrongStatus = store.loadContext('credito-dmn');
    controller.expectOne('/api/v1/kie-engines/credito-dmn').flush(sampleEngine);
    await Promise.resolve();
    await Promise.resolve();
    controller
      .expectOne('/api/v1/kie-engines/credito-dmn/draft')
      .flush({ status: 400, code: 'KIE_DRAFT_NOT_FOUND', detail: 'Bad' }, { status: 400, statusText: 'Bad' });
    await wrongStatus;
    expect(store.error()?.status).toBe(400);
    expect(store.draft()).toBeNull();

    const wrongCode404 = store.loadContext('credito-dmn');
    controller.expectOne('/api/v1/kie-engines/credito-dmn').flush(sampleEngine);
    await Promise.resolve();
    await Promise.resolve();
    controller
      .expectOne('/api/v1/kie-engines/credito-dmn/draft')
      .flush({ status: 404, code: 'KIE_ENGINE_NOT_FOUND', detail: 'Outro' }, { status: 404, statusText: 'Not Found' });
    await wrongCode404;
    expect(store.error()?.code).toBe('KIE_ENGINE_NOT_FOUND');
  });

  it('deve simular DMN, gerenciar modos/alvos, capturar falhas e suportar clearResult/reset completo', async () => {
    const loadPromise = store.loadContext('credito-dmn');
    controller.expectOne('/api/v1/kie-engines/credito-dmn').flush(sampleEngine);
    await Promise.resolve();
    await Promise.resolve();
    controller.expectOne('/api/v1/kie-engines/credito-dmn/draft').flush(sampleDraft);
    await loadPromise;

    const simOk = store.simulate('credito-dmn', {
      target: 'DRAFT',
      versionNumber: null,
      input: { score: 800 },
      decisionNames: [],
    });
    expect(store.simulating()).toBe(true);
    expect(store.canSimulate()).toBe(false);
    controller.expectOne('/api/v1/kie-engines/credito-dmn/simulate').flush(sampleResult);
    expect(await simOk).toEqual(sampleResult);
    expect(store.simulating()).toBe(false);
    expect(store.canSimulate()).toBe(true);
    expect(store.result()).toEqual(sampleResult);

    // Simulação falha limpa resultado anterior ao falhar? Verifica erro e limpeza em setTarget/clearError/clearResult
    const simFail = store.simulate('credito-dmn', {
      target: 'PUBLISHED',
      versionNumber: 1,
      input: { score: 700 },
      decisionNames: [],
    });
    expect(store.error()).toBeNull();
    controller
      .expectOne('/api/v1/kie-engines/credito-dmn/simulate')
      .flush(
        { status: 404, code: 'KIE_SNAPSHOT_NOT_FOUND', detail: 'Sem versão publicada' },
        { status: 404, statusText: 'Not Found' }
      );
    expect(await simFail).toBeNull();
    expect(store.simulating()).toBe(false);
    expect(store.error()?.code).toBe('KIE_SNAPSHOT_NOT_FOUND');

    // Troca alvo limpa erro e resultado, mantendo versionNumber somente em PUBLISHED
    store.setVersionNumber(3);
    store.setTarget('PUBLISHED');
    expect(store.target()).toBe('PUBLISHED');
    expect(store.error()).toBeNull();
    expect(store.result()).toBeNull();
    expect(store.versionNumber()).toBe(3);

    store.setTarget('DRAFT');
    expect(store.versionNumber()).toBeNull();

    // Repopula resultado/erro/version e valida clearResult + reset
    const simOk2 = store.simulate('credito-dmn', {
      target: 'DRAFT',
      versionNumber: null,
      input: { score: 800 },
      decisionNames: [],
    });
    controller.expectOne('/api/v1/kie-engines/credito-dmn/simulate').flush(sampleResult);
    await simOk2;
    expect(store.result()).toEqual(sampleResult);

    store.clearResult();
    expect(store.result()).toBeNull();

    // Popula erro, resultado, version e modo para testar reset completo
    const simOk3 = store.simulate('credito-dmn', {
      target: 'DRAFT',
      versionNumber: null,
      input: { score: 800 },
      decisionNames: [],
    });
    controller.expectOne('/api/v1/kie-engines/credito-dmn/simulate').flush(sampleResult);
    await simOk3;
    const simFail2 = store.simulate('credito-dmn', {
      target: 'DRAFT',
      versionNumber: null,
      input: { score: 800 },
      decisionNames: [],
    });
    controller
      .expectOne('/api/v1/kie-engines/credito-dmn/simulate')
      .flush({ status: 500, detail: 'Erro' }, { status: 500, statusText: 'Err' });
    await simFail2;
    store.setVersionNumber(7);
    store.setInputMode('JSON');

    store.reset();
    expect(store.engine()).toBeNull();
    expect(store.draft()).toBeNull();
    expect(store.result()).toBeNull();
    expect(store.loading()).toBe(false);
    expect(store.simulating()).toBe(false);
    expect(store.error()).toBeNull();
    expect(store.target()).toBe('DRAFT');
    expect(store.versionNumber()).toBeNull();
    expect(store.inputMode()).toBe('FORM');
  });
});
