import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideZonelessChangeDetection } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { EngineResponse } from '../../../engines/models/engine.model';
import { DecisionTableEditorPageComponent } from './decision-table-editor.page';

describe('DecisionTableEditorPageComponent', () => {
  let controller: HttpTestingController;

  const fullEngine: EngineResponse = {
    id: 'eng-1',
    engineKey: 'elegibilidade-credito',
    name: 'Elegibilidade de Crédito',
    description: 'Motor PF',
    inputFields: [
      { name: 'idade', type: 'NUMBER', required: true, description: null },
      { name: 'clienteVip', type: 'BOOLEAN', required: false, description: null },
      { name: 'uf', type: 'STRING', required: true, description: null },
      { name: 'tags', type: 'LIST', required: false, description: null },
    ],
    outputFields: [
      { name: 'aprovado', type: 'BOOLEAN', description: null },
      { name: 'limiteSugerido', type: 'NUMBER', description: null },
      { name: 'motivo', type: 'STRING', description: null },
      { name: 'etiquetas', type: 'LIST', description: null },
    ],
    latestPublishedVersion: null,
    version: 0,
    createdAt: '2026-11-20T19:00:00Z',
    updatedAt: '2026-11-20T19:00:00Z',
  };

  async function flushMicrotasks(): Promise<void> {
    await Promise.resolve();
    await Promise.resolve();
    await Promise.resolve();
  }

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [DecisionTableEditorPageComponent],
      providers: [
        provideZonelessChangeDetection(),
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
      ],
    }).compileComponents();

    controller = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    controller.verify();
  });

  it('CT-11 / CT-01: deve exibir estado vazio, iniciar tabela com defaults tipados, gerenciar regras/condições e enviar PUT completo', async () => {
    const fixture = TestBed.createComponent(DecisionTableEditorPageComponent);
    fixture.componentRef.setInput('engineKey', 'elegibilidade-credito');
    fixture.detectChanges();

    const el = fixture.nativeElement as HTMLElement;
    expect(el.querySelector('[aria-busy="true"]')?.textContent).toContain('Carregando');

    controller.expectOne('/api/v1/engines/elegibilidade-credito').flush(fullEngine);
    await flushMicrotasks();

    controller
      .expectOne('/api/v1/engines/elegibilidade-credito/draft')
      .flush(
        { title: 'Sem rascunho', status: 404, detail: 'Ausente.', code: 'DRAFT_NOT_FOUND' },
        { status: 404, statusText: 'Not Found' }
      );
    await flushMicrotasks();
    await fixture.whenStable();

    expect(el.textContent).toContain('Nenhum rascunho criado');
    expect(el.textContent).not.toContain('Versão do rascunho:');

    const startBtn = Array.from(el.querySelectorAll('button')).find((b) =>
      b.textContent?.includes('Criar tabela de decisão')
    ) as HTMLButtonElement;
    startBtn.click();
    await fixture.whenStable();

    // Verifica regra inicial criada com todos os defaults por FieldType
    expect((el.querySelector('#rule-0-id') as HTMLInputElement).value).toBe('regra-1');
    expect((el.querySelector('#rule-0-priority') as HTMLInputElement).value).toBe('100');
    expect((el.querySelector('#rule-0-desc') as HTMLInputElement).value).toBe('');
    expect((el.querySelector('#rule-0-enabled') as HTMLInputElement).checked).toBe(true);
    expect((el.querySelector('#rule-0-cond-0-field') as HTMLSelectElement).value).toBe('idade');
    expect((el.querySelector('#rule-0-cond-0-op') as HTMLSelectElement).value).toBe('EQUALS');
    expect((el.querySelector('#rule-0-cond-0-val') as HTMLInputElement).value).toBe('0');

    expect((el.querySelector('#rule-0-out-aprovado') as HTMLSelectElement).value).toBe('false');
    expect((el.querySelector('#rule-0-out-limiteSugerido') as HTMLInputElement).value).toBe('0');
    expect((el.querySelector('#rule-0-out-motivo') as HTMLInputElement).value).toBe('PADRAO');
    expect((el.querySelector('#rule-0-out-etiquetas') as HTMLInputElement).value).toBe('');
    expect((el.querySelector('#default-out-aprovado') as HTMLSelectElement).value).toBe('false');
    expect((el.querySelector('#default-out-motivo') as HTMLInputElement).value).toBe('PADRAO');

    // Altera Hit Policy para FIRST
    const policySelect = el.querySelector('#hit-policy-select') as HTMLSelectElement;
    policySelect.value = 'FIRST';
    policySelect.dispatchEvent(new Event('change'));
    await fixture.whenStable();
    expect(el.textContent).toContain('FIRST: vence a primeira regra satisfeita');

    // Edita metadados da regra 1 (incluindo trim no id e descrição em branco -> null)
    const idInput0 = el.querySelector('#rule-0-id') as HTMLInputElement;
    idInput0.value = '  regra-vip  ';
    idInput0.dispatchEvent(new Event('input'));

    const priorityInput0 = el.querySelector('#rule-0-priority') as HTMLInputElement;
    priorityInput0.value = 'abc'; // NaN -> fallback 0
    priorityInput0.dispatchEvent(new Event('input'));
    await fixture.whenStable();
    expect((el.querySelector('#rule-0-priority') as HTMLInputElement).value).toBe('0');

    priorityInput0.value = '200';
    priorityInput0.dispatchEvent(new Event('input'));

    const descInput0 = el.querySelector('#rule-0-desc') as HTMLInputElement;
    descInput0.value = '   ';
    descInput0.dispatchEvent(new Event('input'));

    // Altera operador e valor da condição 0
    const condOp0 = el.querySelector('#rule-0-cond-0-op') as HTMLSelectElement;
    condOp0.value = 'GREATER_OR_EQUAL';
    condOp0.dispatchEvent(new Event('change'));

    const condVal0 = el.querySelector('#rule-0-cond-0-val') as HTMLInputElement;
    condVal0.value = '21';
    condVal0.dispatchEvent(new Event('input'));
    await fixture.whenStable();

    // Adiciona segunda condição na regra 1 e troca para campo BOOLEAN (clienteVip)
    const addCondBtn0 = el.querySelector(
      '[aria-label="Condições da regra 1"] button'
    ) as HTMLButtonElement;
    addCondBtn0.click();
    await fixture.whenStable();

    const fieldSelect1 = el.querySelector('#rule-0-cond-1-field') as HTMLSelectElement;
    fieldSelect1.value = 'clienteVip';
    fieldSelect1.dispatchEvent(new Event('change'));
    await fixture.whenStable();

    // Deve filtrar operadores para BOOLEAN e renderizar select booleano com 'true' padrão
    const opSelect1 = el.querySelector('#rule-0-cond-1-op') as HTMLSelectElement;
    const opOptions = Array.from(opSelect1.querySelectorAll('option')).map((o) => o.value);
    expect(opOptions).toEqual(['EQUALS', 'NOT_EQUALS']);

    const boolValSelect = el.querySelector('#rule-0-cond-1-val') as HTMLSelectElement;
    expect(boolValSelect.value).toBe('true');
    boolValSelect.value = 'false';
    boolValSelect.dispatchEvent(new Event('change'));
    await fixture.whenStable();

    // Ao alternar novamente para um campo que preserve operador compatível (ex: STRING uf), não redefine valor se já for false/true
    fieldSelect1.value = 'uf';
    fieldSelect1.dispatchEvent(new Event('change'));
    await fixture.whenStable();
    // E ao voltar para clienteVip com valor 'false' já válido, mantém 'false' em vez de forçar 'true'
    fieldSelect1.value = 'clienteVip';
    fieldSelect1.dispatchEvent(new Event('change'));
    await fixture.whenStable();
    expect((el.querySelector('#rule-0-cond-1-val') as HTMLSelectElement).value).toBe('false');
    // Garante que a condição 0 não foi afetada pelas edições da condição 1
    expect((el.querySelector('#rule-0-cond-0-field') as HTMLSelectElement).value).toBe('idade');
    expect((el.querySelector('#rule-0-cond-0-op') as HTMLSelectElement).value).toBe('GREATER_OR_EQUAL');
    expect((el.querySelector('#rule-0-cond-0-val') as HTMLInputElement).value).toBe('21');

    // Atualiza saídas da regra 1 e defaultOutput (incluindo omissão de campo vazio)
    const outAprovado0 = el.querySelector('#rule-0-out-aprovado') as HTMLSelectElement;
    outAprovado0.value = 'true';
    outAprovado0.dispatchEvent(new Event('change'));

    const outLimite0 = el.querySelector('#rule-0-out-limiteSugerido') as HTMLInputElement;
    outLimite0.value = '5000';
    outLimite0.dispatchEvent(new Event('input'));

    const outMotivo0 = el.querySelector('#rule-0-out-motivo') as HTMLInputElement;
    outMotivo0.value = 'APROVADO_VIP';
    outMotivo0.dispatchEvent(new Event('input'));

    const defMotivo = el.querySelector('#default-out-motivo') as HTMLInputElement;
    defMotivo.value = '  ';
    defMotivo.dispatchEvent(new Event('input'));
    await fixture.whenStable();

    // Adiciona regra 2 e depois regra 3 temporária para testar + Adicionar regra e Remover regra
    const addRuleBtn = Array.from(el.querySelectorAll('button')).find((b) =>
      b.textContent?.includes('+ Adicionar regra')
    ) as HTMLButtonElement;
    addRuleBtn.click();
    await fixture.whenStable();
    expect((el.querySelector('#rule-1-id') as HTMLInputElement).value).toBe('regra-2');

    addRuleBtn.click();
    await fixture.whenStable();
    expect(el.querySelectorAll('.rule-card').length).toBe(3);

    const removeRule3Btn = el.querySelector('button[aria-label="Remover regra 3"]') as HTMLButtonElement;
    removeRule3Btn.click();
    await fixture.whenStable();
    expect(el.querySelectorAll('.rule-card').length).toBe(2);

    // Submete salvamento e valida payload enviado no PUT
    (el.querySelector('form') as HTMLFormElement).dispatchEvent(new Event('submit'));
    const putReq = controller.expectOne('/api/v1/engines/elegibilidade-credito/draft');
    expect(putReq.request.method).toBe('PUT');
    expect(putReq.request.body).toEqual({
      ruleType: 'DECISION_TABLE',
      hitPolicy: 'FIRST',
      rules: [
        {
          id: 'regra-vip',
          order: 0,
          priority: 200,
          description: null,
          enabled: true,
          conditions: [
            { field: 'idade', operator: 'GREATER_OR_EQUAL', value: 21 },
            { field: 'clienteVip', operator: 'EQUALS', value: false },
          ],
          outputs: {
            aprovado: true,
            limiteSugerido: 5000,
            motivo: 'APROVADO_VIP',
          },
        },
        {
          id: 'regra-2',
          order: 1,
          priority: 100,
          description: null,
          enabled: true,
          conditions: [{ field: 'idade', operator: 'EQUALS', value: 0 }],
          outputs: {
            aprovado: false,
            limiteSugerido: 0,
            motivo: 'PADRAO',
          },
        },
      ],
      defaultOutput: {
        aprovado: false,
        limiteSugerido: 0,
      },
      version: null,
    });

    putReq.flush({
      id: 'draft-1',
      engineKey: 'elegibilidade-credito',
      ruleType: 'DECISION_TABLE',
      hitPolicy: 'FIRST',
      rules: putReq.request.body.rules,
      defaultOutput: putReq.request.body.defaultOutput,
      basedOnVersion: null,
      version: 0,
      updatedBy: 'analista',
      createdAt: '2026-11-20T19:00:00Z',
      updatedAt: '2026-11-20T19:01:00Z',
    });
    await flushMicrotasks();
    await fixture.whenStable();

    expect(el.textContent).toContain('Versão do rascunho: v0');
    expect(el.querySelector('[role="status"]')?.textContent).toContain('v0');
    expect((el.querySelector('#default-out-motivo') as HTMLInputElement).value).toBe('');
    expect((el.querySelector('#rule-0-out-etiquetas') as HTMLInputElement).value).toBe('');
  });

  it('CT-02 / CT-12: deve reordenar regras (subir/descer), remover condições, alertar múltiplos fallbacks e preservar estado em erro ProblemDetail', async () => {
    const fixture = TestBed.createComponent(DecisionTableEditorPageComponent);
    fixture.componentRef.setInput('engineKey', 'elegibilidade-credito');
    fixture.detectChanges();

    controller.expectOne('/api/v1/engines/elegibilidade-credito').flush(fullEngine);
    await flushMicrotasks();

    controller.expectOne('/api/v1/engines/elegibilidade-credito/draft').flush({
      id: 'd1',
      engineKey: 'elegibilidade-credito',
      ruleType: 'DECISION_TABLE',
      hitPolicy: 'PRIORITY',
      rules: [
        {
          id: 'regra-a',
          order: 0,
          priority: 100,
          description: 'Regra A',
          enabled: true,
          conditions: [{ field: 'idade', operator: 'GREATER_OR_EQUAL', value: 21 }],
          outputs: { aprovado: true, motivo: 'A' },
        },
        {
          id: 'regra-b',
          order: 1,
          priority: 50,
          description: null,
          enabled: false,
          conditions: [],
          outputs: { aprovado: false, motivo: 'B' },
        },
      ],
      defaultOutput: { aprovado: false, motivo: 'PADRAO' },
      basedOnVersion: null,
      version: 0,
      updatedBy: 'analista',
      createdAt: '2026-11-20T19:00:00Z',
      updatedAt: '2026-11-20T19:00:00Z',
    });
    await flushMicrotasks();
    await fixture.whenStable();

    const el = fixture.nativeElement as HTMLElement;
    expect((el.querySelector('#rule-0-id') as HTMLInputElement).value).toBe('regra-a');
    expect((el.querySelector('#rule-0-desc') as HTMLInputElement).value).toBe('Regra A');
    expect((el.querySelector('#rule-1-id') as HTMLInputElement).value).toBe('regra-b');
    expect((el.querySelector('#rule-1-desc') as HTMLInputElement).value).toBe('');
    expect(el.textContent).toContain('Fallback (sem condições)');
    expect(el.textContent).toContain('Desabilitada');

    // Move regra 1 para baixo (descer) e depois regra 2 para cima (voltar)
    const moveDown0 = el.querySelector('button[aria-label="Mover regra 1 para baixo"]') as HTMLButtonElement;
    moveDown0.click();
    await fixture.whenStable();
    expect((el.querySelector('#rule-0-id') as HTMLInputElement).value).toBe('regra-b');
    expect((el.querySelector('#rule-1-id') as HTMLInputElement).value).toBe('regra-a');

    // Botão subir da primeira regra e descer da última regra devem estar desabilitados
    expect((el.querySelector('button[aria-label="Mover regra 1 para cima"]') as HTMLButtonElement).disabled).toBe(true);
    expect((el.querySelector('button[aria-label="Mover regra 2 para baixo"]') as HTMLButtonElement).disabled).toBe(true);

    // Move regra 2 para cima novamente (CT-12) e alterna enabled + descrição com espaços
    const moveUpBtn = el.querySelector('button[aria-label="Mover regra 2 para cima"]') as HTMLButtonElement;
    moveUpBtn.click();
    await fixture.whenStable();
    expect((el.querySelector('#rule-0-id') as HTMLInputElement).value).toBe('regra-a');
    expect((el.querySelector('#rule-1-id') as HTMLInputElement).value).toBe('regra-b');

    const enabledCheckbox1 = el.querySelector('#rule-1-enabled') as HTMLInputElement;
    enabledCheckbox1.checked = true;
    enabledCheckbox1.dispatchEvent(new Event('change'));

    const descInput0 = el.querySelector('#rule-0-desc') as HTMLInputElement;
    descInput0.value = '  Regra A revisada  ';
    descInput0.dispatchEvent(new Event('input'));
    await fixture.whenStable();

    // Remove condição da regra 1 para criar 2 fallbacks e disparar alerta local RN-004
    const removeCond0Btn = el.querySelector(
      'button[aria-label="Remover condição 1 da regra 1"]'
    ) as HTMLButtonElement;
    removeCond0Btn.click();
    await fixture.whenStable();
    expect(el.textContent).toContain('É permitida no máximo 1 linha fallback (RN-004)');

    // Simula erro 409 ao salvar e garante preservação das linhas (CT-12)
    (el.querySelector('form') as HTMLFormElement).dispatchEvent(new Event('submit'));
    const failPut = controller.expectOne('/api/v1/engines/elegibilidade-credito/draft');
    expect(failPut.request.method).toBe('PUT');
    expect(failPut.request.body.rules[0].description).toBe('Regra A revisada');
    expect(failPut.request.body.rules[1].enabled).toBe(true);
    failPut.flush(
      {
        title: 'Conflito de concorrência otimista',
        status: 409,
        detail: 'O rascunho foi modificado por outro usuário.',
        code: 'OPTIMISTIC_LOCK_CONFLICT',
      },
      { status: 409, statusText: 'Conflict' }
    );
    await flushMicrotasks();
    await fixture.whenStable();

    const apiAlert = el.querySelector('app-problem-detail-alert [role="alert"]');
    expect(apiAlert?.textContent).toContain('OPTIMISTIC_LOCK_CONFLICT');
    expect((el.querySelector('#rule-0-id') as HTMLInputElement).value).toBe('regra-a');
    expect((el.querySelector('#rule-1-id') as HTMLInputElement).value).toBe('regra-b');

    // Fecha o alerta de erro via botão dispensar
    const dismissBtn = el.querySelector('app-problem-detail-alert button') as HTMLButtonElement;
    dismissBtn.click();
    await fixture.whenStable();
    expect(el.querySelector('app-problem-detail-alert [role="alert"]')).toBeNull();

    // Salva com sucesso alterando HitPolicy no retorno do servidor
    (el.querySelector('form') as HTMLFormElement).dispatchEvent(new Event('submit'));
    const okPut = controller.expectOne('/api/v1/engines/elegibilidade-credito/draft');
    okPut.flush({
      id: 'd1',
      engineKey: 'elegibilidade-credito',
      ruleType: 'DECISION_TABLE',
      hitPolicy: 'FIRST',
      rules: okPut.request.body.rules,
      defaultOutput: {},
      basedOnVersion: null,
      version: 1,
      updatedBy: 'analista',
      createdAt: '2026-11-20T19:00:00Z',
      updatedAt: '2026-11-20T19:05:00Z',
    });
    await flushMicrotasks();
    await fixture.whenStable();

    expect(el.querySelector('[role="status"]')?.textContent).toContain('v1');
    expect((el.querySelector('#hit-policy-select') as HTMLSelectElement).value).toBe('FIRST');
    expect((el.querySelector('#default-out-aprovado') as HTMLSelectElement).value).toBe('');
  });

  it('CT-11 / addCondition: deve usar valor padrão true quando primeiro input do contrato for BOOLEAN e limpar estado ao trocar para motor sem rascunho', async () => {
    const boolFirstEngine: EngineResponse = {
      ...fullEngine,
      engineKey: 'motor-bool',
      inputFields: [{ name: 'ativo', type: 'BOOLEAN', required: true, description: null }],
    };

    const fixture = TestBed.createComponent(DecisionTableEditorPageComponent);
    fixture.componentRef.setInput('engineKey', 'elegibilidade-credito');
    fixture.detectChanges();

    controller.expectOne('/api/v1/engines/elegibilidade-credito').flush(fullEngine);
    await flushMicrotasks();
    controller.expectOne('/api/v1/engines/elegibilidade-credito/draft').flush({
      id: 'd1',
      engineKey: 'elegibilidade-credito',
      ruleType: 'DECISION_TABLE',
      hitPolicy: 'PRIORITY',
      rules: [
        {
          id: 'regra-existente',
          order: 0,
          priority: 10,
          description: 'Desc',
          enabled: true,
          conditions: [],
          outputs: { aprovado: true },
        },
      ],
      defaultOutput: { aprovado: false },
      basedOnVersion: null,
      version: 2,
      updatedBy: null,
      createdAt: '2026-11-20T19:00:00Z',
      updatedAt: '2026-11-20T19:00:00Z',
    });
    await flushMicrotasks();
    await fixture.whenStable();
    expect(fixture.nativeElement.textContent).toContain('v2');

    // Troca engineKey para outro motor sem rascunho -> deve resetar estado anterior
    fixture.componentRef.setInput('engineKey', 'motor-bool');
    fixture.detectChanges();

    controller.expectOne('/api/v1/engines/motor-bool').flush(boolFirstEngine);
    await flushMicrotasks();
    controller
      .expectOne('/api/v1/engines/motor-bool/draft')
      .flush(
        { title: 'Sem rascunho', status: 404, detail: 'Ausente.', code: 'DRAFT_NOT_FOUND' },
        { status: 404, statusText: 'Not Found' }
      );
    await flushMicrotasks();
    await fixture.whenStable();

    const el = fixture.nativeElement as HTMLElement;
    expect(el.textContent).toContain('Nenhum rascunho criado');
    expect(el.textContent).not.toContain('Versão do rascunho:');

    const startBtn = Array.from(el.querySelectorAll('button')).find((b) =>
      b.textContent?.includes('Criar tabela de decisão')
    ) as HTMLButtonElement;
    startBtn.click();
    await fixture.whenStable();

    // Regra inicial tem condição booleana 'true'; adiciona segunda condição booleana também via addCondition
    const addCondBtn = el.querySelector('[aria-label="Condições da regra 1"] button') as HTMLButtonElement;
    addCondBtn.click();
    await fixture.whenStable();

    expect((el.querySelector('#rule-0-cond-1-field') as HTMLSelectElement).value).toBe('ativo');
    expect((el.querySelector('#rule-0-cond-1-val') as HTMLSelectElement).value).toBe('true');
  });
});
