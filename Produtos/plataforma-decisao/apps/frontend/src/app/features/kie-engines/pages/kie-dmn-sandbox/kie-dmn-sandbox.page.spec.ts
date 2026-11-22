import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideZonelessChangeDetection } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap, provideRouter } from '@angular/router';
import { KieDmnSandboxStore } from '../../data/kie-dmn-sandbox.store';
import { KieDmnDraftResponse } from '../../models/kie-dmn-draft.model';
import { SimulateKieDmnResponse } from '../../models/kie-dmn-sandbox.model';
import { KieEngineResponse } from '../../models/kie-engine.model';
import { KieDmnSandboxPageComponent } from './kie-dmn-sandbox.page';

describe('KieDmnSandboxPageComponent', () => {
  let controller: HttpTestingController;
  let store: KieDmnSandboxStore;
  let queryParamsMap = convertToParamMap({});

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
      inputDataNames: ['score', 'vip'],
    },
    xmlSizeBytes: 14,
    basedOnVersion: null,
    version: 0,
    updatedBy: 'ana',
    createdAt: '2026-11-21T22:00:00Z',
    updatedAt: '2026-11-21T22:00:00Z',
  };

  const flushMicrotasks = async (): Promise<void> => {
    await Promise.resolve();
    await Promise.resolve();
    await Promise.resolve();
  };

  const mountPage = async (
    draftStatus = 200,
    draftBody: KieDmnDraftResponse | Record<string, unknown> = sampleDraft
  ): Promise<ComponentFixture<KieDmnSandboxPageComponent>> => {
    const fixture = TestBed.createComponent(KieDmnSandboxPageComponent);
    fixture.componentRef.setInput('engineKey', 'credito-dmn');
    fixture.detectChanges();

    controller.expectOne('/api/v1/kie-engines/credito-dmn').flush(sampleEngine);
    await flushMicrotasks();

    const draftReq = controller.expectOne('/api/v1/kie-engines/credito-dmn/draft');
    if (draftStatus >= 400) {
      draftReq.flush(draftBody, { status: draftStatus, statusText: 'Not Found' });
    } else {
      draftReq.flush(draftBody);
    }

    await flushMicrotasks();
    fixture.detectChanges();
    return fixture;
  };

  beforeEach(async () => {
    queryParamsMap = convertToParamMap({});
    await TestBed.configureTestingModule({
      imports: [KieDmnSandboxPageComponent],
      providers: [
        provideZonelessChangeDetection(),
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
        {
          provide: ActivatedRoute,
          useValue: {
            get snapshot() {
              return { queryParamMap: queryParamsMap };
            },
          },
        },
      ],
    }).compileComponents();

    controller = TestBed.inject(HttpTestingController);
    store = TestBed.inject(KieDmnSandboxStore);
  });

  afterEach(() => {
    controller.verify();
  });

  it('deve simular em FORM, anunciar status em andamento/erro FEEL e alternar decisões', async () => {
    // Carregamento inicial bloqueia submissão enquanto loading = true e ignora version=3 com target=DRAFT
    queryParamsMap = convertToParamMap({ target: 'DRAFT', version: '3' });
    const fixture = TestBed.createComponent(KieDmnSandboxPageComponent);
    fixture.componentRef.setInput('engineKey', 'credito-dmn');
    fixture.detectChanges();
    expect(store.versionNumber()).toBeNull();

    // Tentar disparar submit antes do motor carregar deve ser no-op (canSimulate = false)
    await (fixture.componentInstance as unknown as { onSimulate: () => Promise<void> }).onSimulate();
    controller.expectNone('/api/v1/kie-engines/credito-dmn/simulate');

    controller.expectOne('/api/v1/kie-engines/credito-dmn').flush(sampleEngine);
    await flushMicrotasks();
    controller.expectOne('/api/v1/kie-engines/credito-dmn/draft').flush(sampleDraft);
    await flushMicrotasks();
    fixture.detectChanges();

    const host = fixture.nativeElement as HTMLElement;
    expect(host.querySelector('[role="status"]')?.textContent?.trim()).toBe('');

    // Clicar na mesma aba FORM é no-op
    host.querySelector<HTMLButtonElement>('#kie-tab-form')!.click();
    fixture.detectChanges();

    // Preenche input em FORM, marca e desmarca checkboxes de decisões e simula diretamente em FORM
    const scoreInput = host.querySelector<HTMLInputElement>('#kie-sandbox-input-score')!;
    scoreInput.value = '650';
    scoreInput.dispatchEvent(new Event('input'));

    const checkboxes = Array.from(host.querySelectorAll<HTMLInputElement>('input[type="checkbox"]'));
    checkboxes[0].checked = true;
    checkboxes[0].dispatchEvent(new Event('change'));
    checkboxes[1].checked = true;
    checkboxes[1].dispatchEvent(new Event('change'));
    // Desmarca segunda decisão para testar filtragem na lista selecionada
    checkboxes[1].checked = false;
    checkboxes[1].dispatchEvent(new Event('change'));
    fixture.detectChanges();

    host.querySelector<HTMLFormElement>('form.sandbox-form')!.dispatchEvent(new Event('submit'));
    fixture.detectChanges();
    expect(host.querySelector('[role="status"]')?.textContent).toContain('Executando simulação DMN no Sandbox...');

    const formReq = controller.expectOne('/api/v1/kie-engines/credito-dmn/simulate');
    expect(formReq.request.body).toEqual({
      target: 'DRAFT',
      versionNumber: null,
      input: { score: 650 },
      decisionNames: ['FaixaRisco'],
    });

    // Retorna com hasErrors=true para cobrir anúncio de alerta FEEL e sem erros depois
    const failEval: SimulateKieDmnResponse = {
      engineKey: 'credito-dmn',
      target: 'DRAFT',
      ruleVersion: null,
      modelNamespace: sampleEngine.modelNamespace,
      modelName: 'CreditoPF',
      hasErrors: true,
      evaluationTimeMs: 2.0,
      outputs: {},
      decisions: [
        {
          decisionId: '_d1',
          decisionName: 'FaixaRisco',
          status: 'FAILED',
          result: null,
          messages: ['Erro FEEL'],
        },
      ],
      messages: [{ severity: 'ERROR', messageType: 'FEEL', sourceId: '_d1', text: 'Falha' }],
    };
    formReq.flush(failEval);
    await flushMicrotasks();
    fixture.detectChanges();

    expect(host.querySelector('[role="status"]')?.textContent).toContain('1 decisão(ões) avaliada(s) com alertas FEEL.');

    // Muda para JSON para garantir que onSimulate em FORM também atualizou jsonText
    host.querySelector<HTMLButtonElement>('#kie-tab-json')!.click();
    fixture.detectChanges();
    expect(JSON.parse(host.querySelector<HTMLTextAreaElement>('#kie-sandbox-json-textarea')!.value)).toEqual({
      score: 650,
    });
  });

  it('deve sincronizar Formulário <-> Editor JSON, validar JSON inválido preservando texto e limpar version <= 0', async () => {
    const fixture = await mountPage();
    const host = fixture.nativeElement as HTMLElement;

    expect(host.querySelector('aside[role="note"]')?.textContent).toContain('somente leitura');

    // Troca para Editor JSON, insere inválido e verifica bloqueio na submissão direta do form
    const jsonTab = host.querySelector<HTMLButtonElement>('#kie-tab-json')!;
    jsonTab.click();
    fixture.detectChanges();

    const textarea = host.querySelector<HTMLTextAreaElement>('#kie-sandbox-json-textarea')!;
    textarea.value = '{ "score": ';
    textarea.dispatchEvent(new Event('input'));
    fixture.detectChanges();
    expect(host.querySelector('p[role="alert"]')?.textContent).toContain('JSON inválido');

    host.querySelector<HTMLButtonElement>('#kie-tab-form')!.click();
    fixture.detectChanges();
    expect(host.querySelector('#kie-sandbox-json-textarea')).not.toBeNull();

    // Dispara submit programaticamente com JSON inválido -> não envia POST e mantém erro/texto
    host.querySelector<HTMLFormElement>('form.sandbox-form')!.dispatchEvent(new Event('submit'));
    await flushMicrotasks();
    controller.expectNone('/api/v1/kie-engines/credito-dmn/simulate');
    expect(host.querySelector<HTMLTextAreaElement>('#kie-sandbox-json-textarea')!.value).toBe('{ "score": ');

    // Corrige JSON, alterna para FORM e simula verificando limpeza de syntaxError e status sem erros
    textarea.value = '{"score": 850, "vip": true}';
    textarea.dispatchEvent(new Event('input'));
    fixture.detectChanges();
    expect(host.querySelector('p[role="alert"]')).toBeNull();

    host.querySelector<HTMLButtonElement>('#kie-tab-form')!.click();
    fixture.detectChanges();
    expect(host.querySelector<HTMLInputElement>('#kie-sandbox-input-vip')!.value).toBe('true');

    host.querySelector<HTMLButtonElement>('button[type="submit"]')!.click();
    await flushMicrotasks();

    const simReq = controller.expectOne('/api/v1/kie-engines/credito-dmn/simulate');
    expect(simReq.request.body).toEqual({
      target: 'DRAFT',
      versionNumber: null,
      input: { score: 850, vip: true },
      decisionNames: [],
    });

    const mockOutcome: SimulateKieDmnResponse = {
      engineKey: 'credito-dmn',
      target: 'DRAFT',
      ruleVersion: null,
      modelNamespace: sampleEngine.modelNamespace,
      modelName: 'CreditoPF',
      hasErrors: false,
      evaluationTimeMs: 1.8,
      outputs: { FaixaRisco: 750 },
      decisions: [
        {
          decisionId: '_d1',
          decisionName: 'FaixaRisco',
          status: 'SUCCEEDED',
          result: 750,
          messages: [],
        },
      ],
      messages: [],
    };
    simReq.flush(mockOutcome);
    await flushMicrotasks();
    fixture.detectChanges();

    expect(host.querySelector('app-kie-dmn-simulation-result-panel')?.textContent).toContain('750');
    expect(host.querySelector('[role="status"]')?.textContent).toContain('1 decisão(ões) avaliada(s) sem erros.');
  });

  it('deve tratar PUBLISHED query param (0/vazio -> null) e erro KIE_SNAPSHOT_NOT_FOUND', async () => {
    // Query version = 0 não é aceito (parsedVer > 0) -> null
    queryParamsMap = convertToParamMap({ target: 'PUBLISHED', version: '0' });
    const fixtureZero = await mountPage(404, {
      status: 404,
      code: 'KIE_DRAFT_NOT_FOUND',
      detail: 'Sem rascunho',
    });
    expect(store.target()).toBe('PUBLISHED');
    expect(store.versionNumber()).toBeNull();

    const versionInput = (fixtureZero.nativeElement as HTMLElement).querySelector<HTMLInputElement>(
      '#kie-sandbox-version-input'
    )!;
    // Informar versão válida e depois limpar ('' -> null) e digitar '0' (-> null)
    versionInput.value = '5';
    versionInput.dispatchEvent(new Event('input'));
    expect(store.versionNumber()).toBe(5);

    versionInput.value = '   ';
    versionInput.dispatchEvent(new Event('input'));
    expect(store.versionNumber()).toBeNull();

    versionInput.value = '0';
    versionInput.dispatchEvent(new Event('input'));
    expect(store.versionNumber()).toBeNull();

    versionInput.value = '4';
    versionInput.dispatchEvent(new Event('input'));
    fixtureZero.detectChanges();

    (fixtureZero.nativeElement as HTMLElement).querySelector<HTMLButtonElement>('button[type="submit"]')!.click();
    await flushMicrotasks();

    const simReq = controller.expectOne('/api/v1/kie-engines/credito-dmn/simulate');
    expect(simReq.request.body).toEqual({
      target: 'PUBLISHED',
      versionNumber: 4,
      input: {},
      decisionNames: [],
    });
    simReq.flush(
      {
        title: 'Snapshot DMN não encontrado',
        status: 404,
        detail: 'Versão 4 não publicada.',
        code: 'KIE_SNAPSHOT_NOT_FOUND',
      },
      { status: 404, statusText: 'Not Found' }
    );
    await flushMicrotasks();
    fixtureZero.detectChanges();

    expect(
      (fixtureZero.nativeElement as HTMLElement).querySelector('app-problem-detail-alert')?.textContent
    ).toContain('KIE_SNAPSHOT_NOT_FOUND');

    // Alterna alvo para DRAFT e confirma aviso de rascunho ausente
    const targetSelect = (fixtureZero.nativeElement as HTMLElement).querySelector<HTMLSelectElement>(
      '#kie-sandbox-target-select'
    )!;
    targetSelect.value = 'DRAFT';
    targetSelect.dispatchEvent(new Event('change'));
    fixtureZero.detectChanges();
    expect((fixtureZero.nativeElement as HTMLElement).textContent).toContain('ainda não possui rascunho');
  });
});
