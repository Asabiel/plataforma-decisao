import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideZonelessChangeDetection } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { EngineResponse } from '../../engines/models/engine.model';
import { RuleDraftResponse } from '../models/rule-draft.model';
import { RuleDraftStore } from './rule-draft.store';

describe('RuleDraftStore', () => {
  let store: RuleDraftStore;
  let controller: HttpTestingController;

  const sampleEngine: EngineResponse = {
    id: 'eng-1',
    engineKey: 'elegibilidade-credito',
    name: 'Elegibilidade de Crédito',
    description: null,
    inputFields: [{ name: 'idade', type: 'NUMBER', required: true, description: null }],
    outputFields: [{ name: 'aprovado', type: 'BOOLEAN', description: null }],
    latestPublishedVersion: null,
    version: 0,
    createdAt: '2026-11-20T19:00:00Z',
    updatedAt: '2026-11-20T19:00:00Z',
  };

  const sampleDraft: RuleDraftResponse = {
    id: 'draft-1',
    engineKey: 'elegibilidade-credito',
    ruleType: 'DECISION_TABLE',
    hitPolicy: 'PRIORITY',
    rules: [
      {
        id: 'regra-1',
        order: 0,
        priority: 100,
        description: null,
        enabled: true,
        conditions: [{ field: 'idade', operator: 'GREATER_OR_EQUAL', value: 18 }],
        outputs: { aprovado: true },
      },
    ],
    defaultOutput: { aprovado: false },
    basedOnVersion: null,
    version: 0,
    updatedBy: 'analista',
    createdAt: '2026-11-20T19:00:00Z',
    updatedAt: '2026-11-20T19:00:00Z',
  };

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideZonelessChangeDetection(), provideHttpClient(), provideHttpClientTesting()],
    });
    store = TestBed.inject(RuleDraftStore);
    controller = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    controller.verify();
  });

  it('deve iniciar com signals limpos e isEmpty false antes de carregar um motor', () => {
    expect(store.engine()).toBeNull();
    expect(store.draft()).toBeNull();
    expect(store.hasDraft()).toBe(false);
    expect(store.loading()).toBe(false);
    expect(store.saving()).toBe(false);
    expect(store.dirty()).toBe(false);
    expect(store.savedSuccess()).toBe(false);
    expect(store.error()).toBeNull();
    expect(store.isEmpty()).toBe(false);
  });

  it('CT-11: deve sinalizar isEmpty=true sem erro quando GET /draft retornar 404 DRAFT_NOT_FOUND e permitir startNewDraft', async () => {
    const loadPromise = store.loadEngineAndDraft('elegibilidade-credito');
    expect(store.loading()).toBe(true);
    expect(store.error()).toBeNull();

    controller.expectOne('/api/v1/engines/elegibilidade-credito').flush(sampleEngine);
    await Promise.resolve();

    controller
      .expectOne('/api/v1/engines/elegibilidade-credito/draft')
      .flush(
        { title: 'Rascunho não encontrado', status: 404, detail: 'Sem rascunho.', code: 'DRAFT_NOT_FOUND' },
        { status: 404, statusText: 'Not Found' }
      );
    await loadPromise;

    expect(store.loading()).toBe(false);
    expect(store.engine()).toEqual(sampleEngine);
    expect(store.draft()).toBeNull();
    expect(store.hasDraft()).toBe(false);
    expect(store.error()).toBeNull();
    expect(store.isEmpty()).toBe(true);

    // Mesmo após salvar diretamente (ex: criação inicial sem pré-rascunho), deve popular draft e hasDraft
    const directSavePromise = store.saveDraft('elegibilidade-credito', {
      ruleType: 'DECISION_TABLE',
      hitPolicy: 'PRIORITY',
      rules: sampleDraft.rules,
      defaultOutput: sampleDraft.defaultOutput,
      version: null,
    });
    controller.expectOne('/api/v1/engines/elegibilidade-credito/draft').flush(sampleDraft);
    await directSavePromise;
    expect(store.draft()).toEqual(sampleDraft);
    expect(store.hasDraft()).toBe(true);
    expect(store.savedSuccess()).toBe(true);
    expect(store.isEmpty()).toBe(false);

    // startNewDraft após erro/sucesso anterior deve limpar error e savedSuccess e marcar dirty
    store.startNewDraft();
    expect(store.hasDraft()).toBe(true);
    expect(store.dirty()).toBe(true);
    expect(store.savedSuccess()).toBe(false);
    expect(store.error()).toBeNull();
  });

  it('CT-01 / CT-02 / CT-12: deve carregar rascunho existente, salvar, limpar flags ao recarregar e tratar falhas preservando estado', async () => {
    const loadPromise = store.loadEngineAndDraft('elegibilidade-credito');
    controller.expectOne('/api/v1/engines/elegibilidade-credito').flush(sampleEngine);
    await Promise.resolve();
    controller.expectOne('/api/v1/engines/elegibilidade-credito/draft').flush(sampleDraft);
    await loadPromise;

    expect(store.hasDraft()).toBe(true);
    expect(store.draft()).toEqual(sampleDraft);
    expect(store.isEmpty()).toBe(false);

    store.markDirty();
    expect(store.dirty()).toBe(true);

    const savePromise = store.saveDraft('elegibilidade-credito', {
      ruleType: 'DECISION_TABLE',
      hitPolicy: 'FIRST',
      rules: sampleDraft.rules,
      defaultOutput: sampleDraft.defaultOutput,
      version: 0,
    });
    expect(store.saving()).toBe(true);
    controller
      .expectOne('/api/v1/engines/elegibilidade-credito/draft')
      .flush({ ...sampleDraft, hitPolicy: 'FIRST', version: 1 });
    const saved = await savePromise;

    expect(saved?.version).toBe(1);
    expect(store.saving()).toBe(false);
    expect(store.dirty()).toBe(false);
    expect(store.savedSuccess()).toBe(true);

    // markDirty após sucesso deve ocultar savedSuccess
    store.markDirty();
    expect(store.dirty()).toBe(true);
    expect(store.savedSuccess()).toBe(false);

    // Erro ao salvar
    const failSavePromise = store.saveDraft('elegibilidade-credito', {
      ruleType: 'DECISION_TABLE',
      hitPolicy: 'FIRST',
      rules: sampleDraft.rules,
      defaultOutput: sampleDraft.defaultOutput,
      version: 0,
    });
    controller
      .expectOne('/api/v1/engines/elegibilidade-credito/draft')
      .flush(
        { title: 'Conflito', status: 409, detail: 'Versão obsoleta.', code: 'OPTIMISTIC_LOCK_CONFLICT' },
        { status: 409, statusText: 'Conflict' }
      );
    expect(await failSavePromise).toBeNull();
    expect(store.error()?.code).toBe('OPTIMISTIC_LOCK_CONFLICT');
    expect(store.savedSuccess()).toBe(false);
    expect(store.saving()).toBe(false);

    // Nova tentativa de salvar enquanto havia erro prévio limpa erro imediatamente no início da chamada
    const retryPromise = store.saveDraft('elegibilidade-credito', {
      ruleType: 'DECISION_TABLE',
      hitPolicy: 'FIRST',
      rules: sampleDraft.rules,
      defaultOutput: sampleDraft.defaultOutput,
      version: 1,
    });
    expect(store.error()).toBeNull();
    controller.expectOne('/api/v1/engines/elegibilidade-credito/draft').flush(sampleDraft);
    await retryPromise;

    // Recarregar enquanto savedSuccess=true e dirty via markDirty deve resetar savedSuccess, dirty e error
    store.markDirty();
    const reloadPromise = store.loadEngineAndDraft('elegibilidade-credito');
    expect(store.loading()).toBe(true);
    expect(store.savedSuccess()).toBe(false);
    expect(store.dirty()).toBe(false);
    expect(store.error()).toBeNull();

    controller.expectOne('/api/v1/engines/elegibilidade-credito').flush(sampleEngine);
    await Promise.resolve();
    // Mesmo após ter um draft salvo, receber 404 DRAFT_NOT_FOUND deve resetar draft para null e hasDraft para false
    controller
      .expectOne('/api/v1/engines/elegibilidade-credito/draft')
      .flush(
        { title: 'Sem rascunho', status: 404, detail: 'Sem rascunho.', code: 'DRAFT_NOT_FOUND' },
        { status: 404, statusText: 'Not Found' }
      );
    await reloadPromise;
    expect(store.draft()).toBeNull();
    expect(store.hasDraft()).toBe(false);
    expect(store.isEmpty()).toBe(true);
  });

  it('CT-09: deve resetar estado e capturar erro quando o motor não existir ou GET /draft retornar 404 sem DRAFT_NOT_FOUND / 500', async () => {
    // Primeiro carrega motor e rascunho válidos para garantir que erros posteriores limpem estado anterior
    const validLoad = store.loadEngineAndDraft('elegibilidade-credito');
    controller.expectOne('/api/v1/engines/elegibilidade-credito').flush(sampleEngine);
    await Promise.resolve();
    controller.expectOne('/api/v1/engines/elegibilidade-credito/draft').flush(sampleDraft);
    await validLoad;
    expect(store.engine()).not.toBeNull();
    expect(store.draft()).not.toBeNull();

    // Motor inexistente (404 ENGINE_NOT_FOUND) limpa engine, draft, hasDraft, error e loading
    const missingEnginePromise = store.loadEngineAndDraft('motor-ausente');
    controller
      .expectOne('/api/v1/engines/motor-ausente')
      .flush(
        { title: 'Não encontrado', status: 404, detail: 'Motor ausente.', code: 'ENGINE_NOT_FOUND' },
        { status: 404, statusText: 'Not Found' }
      );
    await missingEnginePromise;

    expect(store.loading()).toBe(false);
    expect(store.engine()).toBeNull();
    expect(store.draft()).toBeNull();
    expect(store.hasDraft()).toBe(false);
    expect(store.error()?.code).toBe('ENGINE_NOT_FOUND');
    expect(store.isEmpty()).toBe(false);

    // Recarrega rascunho para testar limpeza em 404 com código diferente de DRAFT_NOT_FOUND
    const secondValidLoad = store.loadEngineAndDraft('elegibilidade-credito');
    controller.expectOne('/api/v1/engines/elegibilidade-credito').flush(sampleEngine);
    await Promise.resolve();
    controller.expectOne('/api/v1/engines/elegibilidade-credito/draft').flush(sampleDraft);
    await secondValidLoad;

    // 404 em GET /draft com code diferente de DRAFT_NOT_FOUND deve ser tratado como erro
    const other404Promise = store.loadEngineAndDraft('elegibilidade-credito');
    controller.expectOne('/api/v1/engines/elegibilidade-credito').flush(sampleEngine);
    await Promise.resolve();
    controller
      .expectOne('/api/v1/engines/elegibilidade-credito/draft')
      .flush(
        { title: 'Não encontrado', status: 404, detail: 'Motor sumiu.', code: 'ENGINE_NOT_FOUND' },
        { status: 404, statusText: 'Not Found' }
      );
    await other404Promise;

    expect(store.draft()).toBeNull();
    expect(store.hasDraft()).toBe(false);
    expect(store.error()?.code).toBe('ENGINE_NOT_FOUND');
    expect(store.isEmpty()).toBe(false);

    // Recarrega para garantir que 500 também limpa draft e hasDraft
    store.clearError();
    expect(store.error()).toBeNull();
    const serverErrPromise = store.loadEngineAndDraft('elegibilidade-credito');
    expect(store.error()).toBeNull();
    controller.expectOne('/api/v1/engines/elegibilidade-credito').flush(sampleEngine);
    await Promise.resolve();
    controller
      .expectOne('/api/v1/engines/elegibilidade-credito/draft')
      .flush({ title: 'Erro', status: 500, detail: 'Falha.' }, { status: 500, statusText: 'Error' });
    await serverErrPromise;

    expect(store.loading()).toBe(false);
    expect(store.draft()).toBeNull();
    expect(store.hasDraft()).toBe(false);
    expect(store.error()?.status).toBe(500);
    expect(store.isEmpty()).toBe(false);

    // startNewDraft também limpa error e define hasDraft true
    store.startNewDraft();
    expect(store.error()).toBeNull();
    expect(store.hasDraft()).toBe(true);
    expect(store.savedSuccess()).toBe(false);
  });
});
