import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideZonelessChangeDetection } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap, provideRouter } from '@angular/router';
import { EngineResponse } from '../../../engines/models/engine.model';
import { SandboxPageComponent } from './sandbox.page';

describe('SandboxPageComponent', () => {
  let controller: HttpTestingController;

  const sampleEngine: EngineResponse = {
    id: 'eng-1',
    engineKey: 'elegibilidade-credito',
    name: 'Elegibilidade de Crédito',
    description: null,
    inputFields: [
      { name: 'idade', type: 'NUMBER', required: true, description: 'Idade mínima' },
      { name: 'uf', type: 'STRING', required: true, description: null },
      { name: 'clienteVip', type: 'BOOLEAN', required: false, description: null },
      { name: 'tags', type: 'LIST', required: false, description: null },
    ],
    outputFields: [{ name: 'aprovado', type: 'BOOLEAN', description: null }],
    latestPublishedVersion: 2,
    version: 0,
    createdAt: '2026-11-20T19:00:00Z',
    updatedAt: '2026-11-20T19:00:00Z',
  };

  async function flushMicrotasks(): Promise<void> {
    await Promise.resolve();
    await Promise.resolve();
    await Promise.resolve();
  }

  function setupTestBed(queryParams: Record<string, string> = {}): void {
    TestBed.configureTestingModule({
      imports: [SandboxPageComponent],
      providers: [
        provideZonelessChangeDetection(),
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
        {
          provide: ActivatedRoute,
          useValue: {
            snapshot: { queryParamMap: convertToParamMap(queryParams) },
          },
        },
      ],
    });
    controller = TestBed.inject(HttpTestingController);
  }

  afterEach(() => {
    controller.verify();
  });

  it('CT-09 / CT-01 / CT-05: deve alternar entre Formulário e JSON sincronizados, validar sintaxe e simular no Sandbox read-only', async () => {
    setupTestBed();
    const fixture = TestBed.createComponent(SandboxPageComponent);
    fixture.componentRef.setInput('engineKey', 'elegibilidade-credito');
    fixture.detectChanges();

    const el = fixture.nativeElement as HTMLElement;
    expect(el.querySelector('[aria-busy="true"]')?.textContent).toContain('Carregando contrato');

    controller.expectOne('/api/v1/engines/elegibilidade-credito').flush(sampleEngine);
    await flushMicrotasks();
    await fixture.whenStable();

    expect(el.querySelector('[role="note"]')?.textContent).toContain(
      'Ambiente Sandbox (somente leitura)'
    );

    // Preenche campos no Formulário Dinâmico
    const idadeInput = el.querySelector('#sandbox-input-idade') as HTMLInputElement;
    idadeInput.value = '28';
    idadeInput.dispatchEvent(new Event('input'));

    const ufInput = el.querySelector('#sandbox-input-uf') as HTMLInputElement;
    ufInput.value = 'SP';
    ufInput.dispatchEvent(new Event('input'));

    const vipSelect = el.querySelector('#sandbox-input-clienteVip') as HTMLSelectElement;
    vipSelect.value = 'true';
    vipSelect.dispatchEvent(new Event('change'));

    const tagsInput = el.querySelector('#sandbox-input-tags') as HTMLInputElement;
    tagsInput.value = 'OURO, 100';
    tagsInput.dispatchEvent(new Event('input'));
    await fixture.whenStable();

    // Clica em aba já ativa (no-op) e depois alterna para Editor JSON verificando sincronização
    (el.querySelector('#tab-form') as HTMLButtonElement).click();
    (el.querySelector('#tab-json') as HTMLButtonElement).click();
    await fixture.whenStable();

    expect(el.querySelector('#tab-json')?.getAttribute('aria-selected')).toBe('true');
    const jsonTextarea = el.querySelector('#sandbox-json-textarea') as HTMLTextAreaElement;
    expect(JSON.parse(jsonTextarea.value)).toEqual({
      idade: 28,
      uf: 'SP',
      clienteVip: true,
      tags: ['OURO', 100],
    });

    // Digita JSON inválido -> erro imediato e impede retorno para FORM
    jsonTextarea.value = '{invalido';
    jsonTextarea.dispatchEvent(new Event('input'));
    await fixture.whenStable();
    expect(el.querySelector('.form-error[role="alert"]')?.textContent).toContain('JSON inválido');
    (el.querySelector('#tab-form') as HTMLButtonElement).click();
    await fixture.whenStable();
    expect(el.querySelector('#tab-json')?.getAttribute('aria-selected')).toBe('true');

    // Corrige JSON e simula pela aba JSON
    jsonTextarea.value = JSON.stringify({ idade: 35, uf: 'RJ', tags: ['VIP'] });
    jsonTextarea.dispatchEvent(new Event('input'));
    await fixture.whenStable();
    expect(el.querySelector('.form-error[role="alert"]')).toBeNull();

    (el.querySelector('form') as HTMLFormElement).dispatchEvent(new Event('submit'));
    const simReqJson = controller.expectOne('/api/v1/engines/elegibilidade-credito/simulate');
    expect(simReqJson.request.body).toEqual({
      target: 'DRAFT',
      versionNumber: null,
      input: { idade: 35, uf: 'RJ', tags: ['VIP'] },
    });
    simReqJson.flush({
      engineKey: 'elegibilidade-credito',
      target: 'DRAFT',
      ruleVersion: null,
      matched: true,
      fallbackApplied: false,
      appliedRuleId: 'regra-vip',
      appliedRuleDescription: 'Aprovação VIP',
      output: { aprovado: true },
      evaluatedRules: [],
      evaluationTimeMs: 0.9,
    });
    await flushMicrotasks();
    await fixture.whenStable();

    expect(el.querySelector('[role="status"][aria-live="polite"]')?.textContent).toContain(
      'regra regra-vip aplicada'
    );

    // Volta para aba FORM e verifica sincronização reversa JSON -> FORM
    (el.querySelector('#tab-form') as HTMLButtonElement).click();
    await fixture.whenStable();
    expect((el.querySelector('#sandbox-input-idade') as HTMLInputElement).value).toBe('35');
    expect((el.querySelector('#sandbox-input-uf') as HTMLInputElement).value).toBe('RJ');
    expect((el.querySelector('#sandbox-input-tags') as HTMLInputElement).value).toBe('VIP');

    // Troca target para PUBLISHED com versão numérica e simula pelo FORM recebendo fallback aplicado
    const targetSelect = el.querySelector('#sandbox-target-select') as HTMLSelectElement;
    targetSelect.value = 'PUBLISHED';
    targetSelect.dispatchEvent(new Event('change'));
    await fixture.whenStable();

    const versionInput = el.querySelector('#sandbox-version-input') as HTMLInputElement;
    versionInput.value = '2';
    versionInput.dispatchEvent(new Event('input'));
    await fixture.whenStable();

    (el.querySelector('form') as HTMLFormElement).dispatchEvent(new Event('submit'));
    const simReqForm = controller.expectOne('/api/v1/engines/elegibilidade-credito/simulate');
    expect(simReqForm.request.body.target).toBe('PUBLISHED');
    expect(simReqForm.request.body.versionNumber).toBe(2);
    simReqForm.flush({
      engineKey: 'elegibilidade-credito',
      target: 'PUBLISHED',
      ruleVersion: 2,
      matched: true,
      fallbackApplied: true,
      appliedRuleId: 'regra-fallback',
      appliedRuleDescription: null,
      output: { aprovado: false },
      evaluatedRules: [],
      evaluationTimeMs: 0.5,
    });
    await flushMicrotasks();
    await fixture.whenStable();

    expect(el.querySelector('[role="status"][aria-live="polite"]')?.textContent).toContain(
      'fallback aplicado (regra-fallback)'
    );

    // Limpa versão para branco -> null e volta para DRAFT
    versionInput.value = '  ';
    versionInput.dispatchEvent(new Event('input'));
    targetSelect.value = 'DRAFT';
    targetSelect.dispatchEvent(new Event('change'));
    await fixture.whenStable();
    expect(el.querySelector('#sandbox-version-input')).toBeNull();
  });

  it('deve ler queryParams iniciais (?target=PUBLISHED&version=3), exibir erro ProblemDetail e tratar RN-009 sem match', async () => {
    setupTestBed({ target: 'PUBLISHED', version: '3' });
    const fixture = TestBed.createComponent(SandboxPageComponent);
    fixture.componentRef.setInput('engineKey', 'elegibilidade-credito');
    fixture.detectChanges();

    controller.expectOne('/api/v1/engines/elegibilidade-credito').flush(sampleEngine);
    await flushMicrotasks();
    await fixture.whenStable();

    const el = fixture.nativeElement as HTMLElement;
    expect((el.querySelector('#sandbox-target-select') as HTMLSelectElement).value).toBe(
      'PUBLISHED'
    );
    expect((el.querySelector('#sandbox-version-input') as HTMLInputElement).value).toBe('3');

    // Simula e recebe 404 SNAPSHOT_NOT_FOUND
    (el.querySelector('form') as HTMLFormElement).dispatchEvent(new Event('submit'));
    const failReq = controller.expectOne('/api/v1/engines/elegibilidade-credito/simulate');
    failReq.flush(
      {
        title: 'Snapshot não encontrado',
        status: 404,
        detail: 'Sem versão publicada.',
        code: 'SNAPSHOT_NOT_FOUND',
      },
      { status: 404, statusText: 'Not Found' }
    );
    await flushMicrotasks();
    await fixture.whenStable();
    expect(el.querySelector('app-problem-detail-alert [role="alert"]')?.textContent).toContain(
      'SNAPSHOT_NOT_FOUND'
    );

    // Dispensa erro e simula RN-009 (matched = false)
    (el.querySelector('app-problem-detail-alert button') as HTMLButtonElement).click();
    await fixture.whenStable();
    expect(el.querySelector('app-problem-detail-alert [role="alert"]')).toBeNull();

    (el.querySelector('form') as HTMLFormElement).dispatchEvent(new Event('submit'));
    const noMatchReq = controller.expectOne('/api/v1/engines/elegibilidade-credito/simulate');
    noMatchReq.flush({
      engineKey: 'elegibilidade-credito',
      target: 'PUBLISHED',
      ruleVersion: 3,
      matched: false,
      fallbackApplied: false,
      appliedRuleId: null,
      appliedRuleDescription: null,
      output: { aprovado: false },
      evaluatedRules: [],
      evaluationTimeMs: 0.3,
    });
    await flushMicrotasks();
    await fixture.whenStable();

    expect(el.querySelector('[role="status"][aria-live="polite"]')?.textContent).toContain(
      'nenhuma regra casou'
    );
  });
});
